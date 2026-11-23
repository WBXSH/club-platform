package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.config.RedisScripts;
import com.g01.club.dto.ResetPasswordDTO;
import com.g01.club.dto.SmsCodeDTO;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.UserStatus;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.TokenVersionStore;
import com.g01.club.service.OperationLogService;
import com.g01.club.service.PasswordResetService;
import com.g01.club.service.SmsSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static com.g01.club.common.constant.RedisCacheConstant.SMS_RESET_CODE_KEY;
import static com.g01.club.common.constant.RedisCacheConstant.SMS_RESET_FAIL_KEY;
import static com.g01.club.common.constant.RedisCacheConstant.SMS_RESET_IP_KEY;
import static com.g01.club.common.constant.RedisCacheConstant.SMS_RESET_LIMIT_KEY;

/**
 * 忘记密码：手机号 + 短信验证码。
 *
 * <p>安全设计：
 * <ul>
 *   <li>同时校验「用户名 + 手机号」——sys_user.phone 无唯一约束，只凭手机号无法定位唯一账号；</li>
 *   <li>验证码 6 位随机、Redis 存储带 TTL、一次性消费（提交成功后立即删除）；</li>
 *   <li>60 秒重发节流 + IP 维度限流，防止被当短信轰炸机；</li>
 *   <li>最多错误 5 次即锁定，必须重新获取验证码，防暴力枚举；</li>
 *   <li>日志与返回体里手机号脱敏，验证码绝不写普通日志（LogSmsSender 仅开发模式打印）；</li>
 *   <li>先写缓存再发短信：发送失败立即删除验证码与冷却键；通道返回空值视为失败，不静默回退；</li>
 *   <li>重置成功后旧 token 立即失效（见 JwtInterceptor），避免旧凭证继续使用。</li>
 * </ul>
 *
 * <p>并发与一致性：
 * <ul>
 *   <li>Lua 脚本集中在 {@code resources/lua/}（计数补 TTL、验证码校验 + 失败计数），
 *       由 {@link RedisScripts} 统一加载，便于复用与单元测试；</li>
 *   <li>「INCR + EXPIRE」合并为一次执行，避免只 INCR 不 EXPIRE 导致计数键永不过期；</li>
 *   <li>「校验验证码 + 失败计数」同样在 Lua 内完成，避免并发下绕过次数上限；</li>
 *   <li>Redis 不受 {@code @Transactional} 管理，验证码清理与 token 版本提升放到事务提交之后，
 *       MySQL 回滚时用户还能用原验证码重试。</li>
 * </ul>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redisTemplate;
    private final SmsSender smsSender;
    private final OperationLogService logService;
    private final TokenVersionStore tokenVersionStore;
    private final RedisScripts redisScripts;

    @Value("${g01.sms.code-ttl-seconds:300}")
    private long codeTtlSeconds;

    @Value("${g01.sms.resend-interval-seconds:60}")
    private long resendIntervalSeconds;

    @Value("${g01.sms.max-attempts:5}")
    private int maxAttempts;

    /** 同一 IP 每分钟允许的发码次数，&lt;=0 表示关闭该限制 */
    @Value("${g01.sms.ip-limit-per-minute:5}")
    private int ipLimitPerMinute;

    /** 调试模式：接口把验证码回传给前端，仅用于没接短信通道时的演示 */
    @Value("${g01.sms.debug:false}")
    private boolean debug;

    @Override
    public String sendResetCode(SmsCodeDTO dto, String clientIp) {
        // 限流放在查库之前：既挡住短信轰炸，也减少批量遍历用户名带来的无效查库
        checkIpLimit(clientIp);

        SysUser user = requireMatchedUser(dto.getUsername(), dto.getPhone());
        String username = user.getUsername();
        String codeKey = SMS_RESET_CODE_KEY + username;
        String failKey = SMS_RESET_FAIL_KEY + username;
        String limitKey = SMS_RESET_LIMIT_KEY + username;

        // 用 setIfAbsent 抢占 60 秒冷却窗口：既是重发节流，也避免两个并发请求各发一条短信。
        // 发送失败会在 catch 中删除该键，用户可立即重试，不会白白被冷却 60 秒。
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(limitKey, "1",
                Duration.ofSeconds(resendIntervalSeconds));
        if (!Boolean.TRUE.equals(acquired)) {
            throw BusinessException.paramError("验证码已发送，请 " + resendIntervalSeconds + " 秒后再试");
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        try {
            // 1) 先落缓存，再发短信：无论通道是同步、异步回调还是慢调用，
            //    只要用户收到短信，缓存里一定已经有可校验的验证码。
            redisTemplate.opsForValue().set(codeKey, code, Duration.ofSeconds(codeTtlSeconds));

            // 2) 再发短信；通道返回空值视为失败，不能静默回退到本地 code。
            String effectiveCode = smsSender.send(user.getPhone(), code, codeTtlSeconds);
            if (effectiveCode == null || effectiveCode.isBlank()) {
                throw new BusinessException(ResultCode.SYSTEM_ERROR,
                        "短信通道未返回验证码，请稍后重试");
            }

            // 3) 通道自己生成验证码时以返回值覆盖缓存，保证"短信里的码 = 缓存里的码"
            if (!effectiveCode.equals(code)) {
                redisTemplate.opsForValue().set(codeKey, effectiveCode,
                        Duration.ofSeconds(codeTtlSeconds));
            }

            // 4) 只有短信确认下发后才清失败计数；清理失败不能反过来让本次发送报错（短信已发出）
            try {
                redisTemplate.delete(failKey);
            } catch (Exception ex) {
                log.warn("发送成功后清理失败计数失败 userId={}，等待 TTL 自然过期", user.getId(), ex);
            }

            log.info("已发送重置密码验证码 userId={} phone={} channel={}",
                    user.getId(), mask(user.getPhone()), smsSender.provider());
            return debug ? effectiveCode : null;
        } catch (BusinessException ex) {
            cleanupFailedSend(codeKey, limitKey, ex);
            throw ex;
        } catch (Exception ex) {
            cleanupFailedSend(codeKey, limitKey, ex);
            log.error("短信发送失败 userId={}", user.getId(), ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "短信发送失败，请稍后重试");
        }
    }

    /**
     * 发送失败后的补偿：删除刚写入的验证码与冷却键。
     * 缓存删除本身失败时只记录，不能覆盖原始异常；验证码还有 TTL 兜底。
     */
    private void cleanupFailedSend(String codeKey, String limitKey, Exception cause) {
        try {
            redisTemplate.delete(List.of(codeKey, limitKey));
        } catch (Exception cleanupEx) {
            cause.addSuppressed(cleanupEx);
            log.error("发送失败后清理 Redis 缓存失败 codeKey={}", codeKey, cleanupEx);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(ResetPasswordDTO dto) {
        SysUser user = requireMatchedUser(dto.getUsername(), dto.getPhone());
        String username = user.getUsername();
        String codeKey = SMS_RESET_CODE_KEY + username;
        String failKey = SMS_RESET_FAIL_KEY + username;

        Long result = redisTemplate.execute(redisScripts.verifySmsCode(), List.of(codeKey, failKey),
                dto.getCode(), String.valueOf(codeTtlSeconds), String.valueOf(maxAttempts));
        if (result == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "验证码校验失败，请稍后重试");
        }
        if (result == -1L) {
            throw BusinessException.paramError("验证码已过期，请重新获取");
        }
        if (result == -2L) {
            throw BusinessException.paramError("验证码错误次数过多，请重新获取验证码");
        }
        if (result > 0L) {
            int left = Math.max(0, maxAttempts - result.intValue());
            throw BusinessException.paramError("验证码错误，还可尝试 " + left + " 次");
        }

        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);

        // @Transactional 只管 MySQL：验证码是「一次性」的，但若 DB 更新失败回滚，
        // 提前删掉验证码会让用户拿着刚收到的短信也无法重试，所以放到提交成功之后。
        Long userId = user.getId();
        afterCommit(() -> cleanupAfterReset(userId, username));

        logService.logUser(user.getId(), "PASSWORD", "RESET", user.getId(), user.getRealName(),
                "通过手机验证码重置密码");
        log.info("重置密码成功 username={} phone={}", username, mask(user.getPhone()));
    }

    /** 事务提交后：删除验证码/限流键，并提升 token 版本让旧 token 失效 */
    private void cleanupAfterReset(Long userId, String username) {
        try {
            redisTemplate.delete(List.of(
                    SMS_RESET_CODE_KEY + username,
                    SMS_RESET_FAIL_KEY + username,
                    SMS_RESET_LIMIT_KEY + username));
        } catch (Exception ex) {
            // 密码已经改成功，不能因为缓存清理失败而报错；验证码本身还有 TTL 兜底
            log.error("重置密码后清理 Redis 缓存失败 username={}", username, ex);
        }
        try {
            // 版本 +1：让该用户重置前签发的所有 token 立即失效（单点踢下线）
            tokenVersionStore.bump(userId);
        } catch (Exception ex) {
            // 版本提升失败只会让旧 token 多存活一会儿，记 error 便于告警
            log.error("提升 token 版本失败 userId={}", userId, ex);
        }
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /**
     * IP 维度限流：固定 60 秒窗口，超过阈值直接拒绝。
     * 计数与 TTL 由 Lua 原子完成，不会出现"计数有、过期时间没有"的键。
     */
    private void checkIpLimit(String clientIp) {
        if (ipLimitPerMinute <= 0) {
            return;
        }
        String ip = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        if (ip.length() > 64) {
            ip = ip.substring(0, 64);
        }
        Long count = redisTemplate.execute(redisScripts.incrWithTtl(),
                List.of(SMS_RESET_IP_KEY + ip), "60");
        if (count != null && count > ipLimitPerMinute) {
            log.warn("发送验证码触发 IP 限流 ip={} count={} limit={}", ip, count, ipLimitPerMinute);
            throw BusinessException.paramError("请求过于频繁，请稍后再试");
        }
    }

    /**
     * 用户名 + 手机号必须同时匹配同一个账号：
     * 一是 phone 没有唯一索引，二是避免"只输手机号"就能探测账号是否存在。
     */
    private SysUser requireMatchedUser(String username, String phone) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null || user.getPhone() == null || !user.getPhone().equals(phone)) {
            throw BusinessException.paramError("用户名与手机号不匹配，请检查后重试");
        }
        if (user.getStatus() != null && user.getStatus() == UserStatus.PENDING.getCode()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号待管理员审核，暂不支持自助重置密码");
        }
        if (user.getStatus() != null && user.getStatus() == UserStatus.DISABLED.getCode()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用，请联系管理员");
        }
        return user;
    }

    private String mask(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}

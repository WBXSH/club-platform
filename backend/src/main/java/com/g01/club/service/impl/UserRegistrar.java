package com.g01.club.service.impl;

import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.RoleEnum;
import com.g01.club.mapper.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static com.g01.club.common.constant.RedisCacheConstant.LOCK_USER_REGISTER_KEY;

/**
 * 账号创建的公共逻辑：布隆过滤器初筛 + Redisson 分布式锁 + 落库 + 回填过滤器。
 *
 * <p>学生注册、审核员注册、管理员创建三条路径共用，避免重复实现锁与防重逻辑。
 */
@Component
@Slf4j
public class UserRegistrar {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RBloomFilter<String> userRegisterCachePenetrationBloomFilter;
    private final RedissonClient redissonClient;

    public UserRegistrar(SysUserMapper userMapper,
                         PasswordEncoder passwordEncoder,
                         @Qualifier("userRegisterCachePenetrationBloomFilter")
                         RBloomFilter<String> userRegisterCachePenetrationBloomFilter,
                         RedissonClient redissonClient) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.userRegisterCachePenetrationBloomFilter = userRegisterCachePenetrationBloomFilter;
        this.redissonClient = redissonClient;
    }

    /**
     * 创建账号（调用方负责权限校验与参数校验）。
     *
     * @param role   角色
     * @param status 初始状态：0 禁用 / 1 启用 / 2 待审核
     */
    @Transactional(rollbackFor = Exception.class)
    public SysUser create(String username, String rawPassword, String realName, String studentNo,
                          RoleEnum role, Long clubId, String phone, String email, int status) {
        if (userRegisterCachePenetrationBloomFilter.contains(username)) {
            throw BusinessException.concurrent("用户名已被注册");
        }
        RLock lock = redissonClient.getLock(LOCK_USER_REGISTER_KEY + username);
        boolean locked = false;
        try {
            locked = lock.tryLock(3, 10, TimeUnit.SECONDS);
            if (!locked) {
                throw BusinessException.concurrent("用户名已被注册");
            }
            SysUser user = new SysUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(rawPassword));
            user.setRealName(realName);
            user.setStudentNo(studentNo);
            user.setRole(role.name());
            user.setClubId(clubId);
            user.setPhone(phone);
            user.setEmail(email);
            user.setStatus(status);
            user.setCreatedAt(LocalDateTime.now());
            user.setUpdatedAt(LocalDateTime.now());
            int inserted = userMapper.insert(user);
            if (inserted < 1) {
                throw new BusinessException(ResultCode.USER_SAVE_ERROR);
            }
            userRegisterCachePenetrationBloomFilter.add(username);
            log.info("账号创建成功 userId={} username={} role={} status={}",
                    user.getId(), username, role.name(), status);
            return user;
        } catch (DuplicateKeyException ex) {
            throw BusinessException.concurrent("用户名或学号已被注册");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw BusinessException.concurrent("注册繁忙，请稍后重试");
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}

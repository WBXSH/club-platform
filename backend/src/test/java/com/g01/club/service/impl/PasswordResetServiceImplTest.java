package com.g01.club.service.impl;

import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.config.RedisScripts;
import com.g01.club.dto.SmsCodeDTO;
import com.g01.club.entity.SysUser;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.TokenVersionStore;
import com.g01.club.service.OperationLogService;
import com.g01.club.service.SmsSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * sendResetCode 的失败补偿与「先写缓存、再发短信」顺序测试。
 *
 * <p>不连 Redis/MySQL：用 Mockito 验证发送失败时一定删除验证码与冷却键，
 * 以及通道返回空值时不会静默把本地验证码当成成功。
 */
@SuppressWarnings("unchecked")
class PasswordResetServiceImplTest {

    private static final String USERNAME = "student01";
    private static final String PHONE = "13800000001";
    private static final String CODE_KEY = "club-platform:sms:reset:code:" + USERNAME;
    private static final String LIMIT_KEY = "club-platform:sms:reset:limit:" + USERNAME;
    private static final String FAIL_KEY = "club-platform:sms:reset:fail:" + USERNAME;

    private SysUserMapper userMapper;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private SmsSender smsSender;
    private PasswordResetServiceImpl service;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        smsSender = mock(SmsSender.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(smsSender.provider()).thenReturn("test");

        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername(USERNAME);
        user.setPhone(PHONE);
        user.setRealName("测试用户");
        user.setStatus(1);
        when(userMapper.selectOne(any())).thenReturn(user);

        service = new PasswordResetServiceImpl(
                userMapper,
                mock(PasswordEncoder.class),
                redisTemplate,
                smsSender,
                mock(OperationLogService.class),
                mock(TokenVersionStore.class),
                new RedisScripts());
        ReflectionTestUtils.setField(service, "codeTtlSeconds", 300L);
        ReflectionTestUtils.setField(service, "resendIntervalSeconds", 60L);
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        // 0 = 关闭 IP 限流，避免单测依赖 Lua/Redis
        ReflectionTestUtils.setField(service, "ipLimitPerMinute", 0);
        ReflectionTestUtils.setField(service, "debug", true);
    }

    private SmsCodeDTO dto() {
        SmsCodeDTO dto = new SmsCodeDTO();
        dto.setUsername(USERNAME);
        dto.setPhone(PHONE);
        return dto;
    }

    @Test
    void 通道返回空值应视为失败并清理缓存() {
        when(smsSender.send(anyString(), anyString(), anyLong())).thenReturn("   ");

        assertThatThrownBy(() -> service.sendResetCode(dto(), "10.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(ResultCode.SYSTEM_ERROR.getCode());
                    assertThat(ex.getMessage()).contains("未返回验证码");
                });

        verify(redisTemplate).delete(anyCollection());
        verify(redisTemplate, never()).delete(FAIL_KEY);
    }

    @Test
    void 通道抛异常应清理验证码与冷却键并保留原始错误码() {
        when(smsSender.send(anyString(), anyString(), anyLong()))
                .thenThrow(new BusinessException(ResultCode.SYSTEM_ERROR, "上游短信网关超时"));

        assertThatThrownBy(() -> service.sendResetCode(dto(), "10.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(ResultCode.SYSTEM_ERROR.getCode());
                    assertThat(ex.getMessage()).isEqualTo("上游短信网关超时");
                });

        verify(redisTemplate).delete(anyCollection());
    }

    @Test
    void 通道返回不同验证码应覆盖缓存且保留冷却窗口() {
        when(smsSender.send(anyString(), anyString(), anyLong())).thenAnswer(invocation -> {
            String generated = invocation.getArgument(1);
            return "000000".equals(generated) ? "111111" : "000000";
        });

        String returned = service.sendResetCode(dto(), "10.0.0.1");

        assertThat(returned).isNotNull();
        verify(valueOps, times(2)).set(eq(CODE_KEY), anyString(), any(Duration.class));
        // 第二次 set 才是通道实际下发的码；冷却键与验证码键都不能被删
        verify(redisTemplate).delete(FAIL_KEY);
        verify(redisTemplate, never()).delete(anyCollection());
    }

    @Test
    void 并发抢占冷却窗口失败时直接拒绝且不发送短信() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        assertThatThrownBy(() -> service.sendResetCode(dto(), "10.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getMessage()).contains("秒后再试"));

        verify(smsSender, never()).send(anyString(), anyString(), anyLong());
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }
}

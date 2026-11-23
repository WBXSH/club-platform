package com.g01.club.security;

import com.g01.club.config.RedisScripts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.g01.club.common.constant.RedisCacheConstant.USER_TOKEN_VERSION_KEY;

/**
 * 用户 token 版本号存储。
 *
 * <p>JWT 是无状态的，无法逐条撤销。这里给每个用户维护一个版本号：
 * <ul>
 *   <li>登录时把当前版本写进 token 的 {@code tv} 声明；</li>
 *   <li>密码重置成功后版本 +1；</li>
 *   <li>拦截器比较 token 版本与当前版本，低版本直接 40100。</li>
 * </ul>
 *
 * <p>与"记录改密时间戳再比较 iat"相比，版本号没有秒级精度窗口：
 * 改密后同一秒内新登录的 token 也能立即生效，旧 token 一定失效。
 *
 * <p>版本键带 TTL（JWT 有效期 + 5 分钟）：键过期时最长寿的旧 token 也已过期，
 * 不会出现"版本归零导致旧 token 复活"。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class TokenVersionStore {

    private final StringRedisTemplate redisTemplate;
    private final JwtUtil jwtUtil;
    private final RedisScripts redisScripts;

    /** 当前版本号；Redis 不可用时按 0 处理（fail-open，避免缓存故障导致无法登录） */
    public long current(Long userId) {
        if (userId == null) {
            return 0L;
        }
        try {
            String value = redisTemplate.opsForValue().get(USER_TOKEN_VERSION_KEY + userId);
            if (value == null || value.isBlank()) {
                return 0L;
            }
            return Long.parseLong(value.trim());
        } catch (Exception ex) {
            log.warn("读取 token 版本失败 userId={}，按 0 处理: {}", userId, ex.getMessage());
            return 0L;
        }
    }

    /** 版本 +1：让该用户此前签发的所有 token 失效 */
    public void bump(Long userId) {
        if (userId == null) {
            return;
        }
        long ttlSeconds = Math.max(60, jwtUtil.getExpireHours() * 3600 + 300);
        try {
            redisTemplate.execute(redisScripts.incrWithTtl(),
                    List.of(USER_TOKEN_VERSION_KEY + userId), String.valueOf(ttlSeconds));
        } catch (Exception ex) {
            log.error("token 版本号自增失败 userId={}", userId, ex);
        }
    }
}

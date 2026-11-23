package com.g01.club.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 生成与解析（jjwt 0.12.x）
 * 负载只放 userId/username/role/clubId，不放密码等敏感信息。
 */
@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);

    @Value("${g01.jwt.secret:}")
    private String secret;

    @Value("${g01.jwt.expire-hours:24}")
    private long expireHours;

    private SecretKey key;

    @PostConstruct
    public void init() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT 密钥未配置或长度不足 32 字节，请通过环境变量 JWT_SECRET 注入（不得写死在代码或配置中）");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        log.info("JWT 初始化完成，有效期 {} 小时", expireHours);
    }

    public String generateToken(LoginUser user) {
        Date now = new Date();
        Date expire = new Date(now.getTime() + expireHours * 3600_000L);
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("realName", user.getRealName())
                .claim("role", user.getRole())
                .claim("clubId", user.getClubId())
                .claim("tv", user.getTokenVersion() == null ? 0L : user.getTokenVersion())
                .issuedAt(now)
                .expiration(expire)
                .signWith(key)
                .compact();
    }

    /**
     * 解析 Token，失败返回 null（由拦截器统一返回 40100）
     */
    public LoginUser parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            LoginUser user = new LoginUser();
            user.setId(Long.valueOf(claims.getSubject()));
            user.setUsername(claims.get("username", String.class));
            user.setRealName(claims.get("realName", String.class));
            user.setRole(claims.get("role", String.class));
            Object clubId = claims.get("clubId");
            if (clubId instanceof Number n) {
                user.setClubId(n.longValue());
            }
            Object tokenVersion = claims.get("tv");
            user.setTokenVersion(tokenVersion instanceof Number n ? n.longValue() : 0L);
            return user;
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Token 解析失败: {}", ex.getMessage());
            return null;
        }
    }

    public long getExpireHours() {
        return expireHours;
    }
}

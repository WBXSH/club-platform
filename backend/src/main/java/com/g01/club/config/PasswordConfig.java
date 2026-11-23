package com.g01.club.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码加密器：BCrypt（自带随机盐，不可逆）。
 * 只引入 spring-security-crypto，不启用完整 Spring Security 过滤链，
 * 鉴权由 JwtInterceptor + Service 层数据范围校验完成。
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

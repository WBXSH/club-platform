package com.g01.club.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口角色限制：标注在 Controller 类或方法上，由 JwtInterceptor 统一校验。
 * 不标注表示"登录即可访问"，具体数据范围仍由 Service 层二次校验。
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    String[] value();

    /**
     * 是否允许匿名访问（仅用于登录/注册/健康检查）
     */
    boolean anonymous() default false;
}

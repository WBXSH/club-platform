package com.g01.club.security;

import com.alibaba.ttl.TransmittableThreadLocal;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;

/**
 * 当前请求的登录用户（ThreadLocal）。请求结束由拦截器清理，避免线程复用串号。
 */
public final class UserContext {

    /**
     *  Alibaba TTL,专门解决线程池场景下 ThreadLocal 上下文传递问题（异步、线程池、@Async、MQ 消费者等传递登录用户信息）。
     */
    private static final ThreadLocal<LoginUser> HOLDER = new TransmittableThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    /**
     * 取当前用户，未登录直接抛 40100（正常情况下不会发生，拦截器已保证）
     */
    public static LoginUser require() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return user;
    }

    public static Long userId() {
        return require().getId();
    }

    public static String userName() {
        return require().getUsername();
    }

    public static String role() {
        return require().getRole();
    }

    public static boolean isAdmin() {
        return require().isAdmin();
    }

    public static void clear() {
        HOLDER.remove();
    }
}

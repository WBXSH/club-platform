package com.g01.club.common.constant;

/**
 *  Redis 缓存常量类
 */
public class RedisCacheConstant {

    /**
     * 用户注册分布式锁
     */
    public static final String LOCK_USER_REGISTER_KEY = "club-platform:lock_user-register:";

    /**
     * 用户登录缓存标识
     */
    public static final String USER_LOGIN_KEY = "club-platform:login:";

    /** 重置密码短信验证码（value = 6 位验证码，带 TTL） */
    public static final String SMS_RESET_CODE_KEY = "club-platform:sms:reset:code:";

    /** 重置密码验证码重发节流（存在即表示冷却中） */
    public static final String SMS_RESET_LIMIT_KEY = "club-platform:sms:reset:limit:";

    /** 重置密码验证码错误次数（超过上限锁定，必须重新获取） */
    public static final String SMS_RESET_FAIL_KEY = "club-platform:sms:reset:fail:";

    /** 发送验证码的 IP 维度限流计数（同一 IP 每分钟最多 N 次） */
    public static final String SMS_RESET_IP_KEY = "club-platform:sms:reset:ip:";

    /**
     * 用户 token 版本号。登录时写入 JWT 的 tv 声明；密码重置后 INCR，
     * 拦截器发现 token 版本低于当前版本即判定为旧凭证，实现"改密即踢下线"。
     */
    public static final String USER_TOKEN_VERSION_KEY = "club-platform:user:token-version:";

}

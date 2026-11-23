package com.g01.club.config;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 集中加载 Redis Lua 脚本。
 *
 * <p>脚本放在 {@code src/main/resources/lua/*.lua}，而不是写成 Java 字符串常量：
 * <ul>
 *   <li>Lua 有独立文件，可读性与 diff 友好，不用在 Java 字符串里转义引号；</li>
 *   <li>可以被单元测试直接加载并断言关键命令，避免"手滑改错一个字符"直到运行时才发现；</li>
 *   <li>多个 Service（验证码、token 版本号）复用同一份脚本，不会各写一份逐渐分叉。</li>
 * </ul>
 *
 * <p>构造时即调用 {@code getScriptAsString()} 触发加载，资源缺失或不可读会直接启动失败，
 * 而不是等到第一次发短信才报错。
 */
@Component
public class RedisScripts {

    private final DefaultRedisScript<Long> incrWithTtl;
    private final DefaultRedisScript<Long> verifySmsCode;

    public RedisScripts() {
        this.incrWithTtl = load("lua/incr_with_ttl.lua");
        this.verifySmsCode = load("lua/verify_sms_code.lua");
    }

    /** INCR 并用 TTL 兜底（KEYS[1]=计数键，ARGV[1]=秒） */
    public DefaultRedisScript<Long> incrWithTtl() {
        return incrWithTtl;
    }

    /** 校验验证码并原子累计失败次数（返回值见 lua 文件头注释） */
    public DefaultRedisScript<Long> verifySmsCode() {
        return verifySmsCode;
    }

    private static DefaultRedisScript<Long> load(String classpath) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(classpath));
        script.setResultType(Long.class);
        // 提前触发资源读取：路径写错/文件缺失时在启动阶段就暴露，而不是第一次发短信才报错
        script.getScriptAsString();
        return script;
    }
}

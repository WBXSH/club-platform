package com.g01.club.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lua 脚本从 classpath 加载的冒烟测试。
 *
 * <p>不启动 Spring、不连 Redis：只验证资源路径正确、脚本内容包含关键命令与返回分支。
 * 这样既能在 CI 里跑，又能挡住「改脚本时手滑写错引号/漏掉 EXPIRE」这类低级错误。
 */
class RedisScriptsTest {

    private final RedisScripts scripts = new RedisScripts();

    @Test
    void 计数脚本应包含INCR与TTL兜底() throws IOException {
        String lua = scripts.incrWithTtl().getScriptAsString();

        assertThat(scripts.incrWithTtl().getResultType()).isEqualTo(Long.class);
        assertThat(lua).contains("redis.call('INCR'");
        assertThat(lua).contains("redis.call('TTL'");
        assertThat(lua).contains("redis.call('EXPIRE'");
        // 关键分支：首次计数或 TTL 丢失时都要补过期时间
        assertThat(lua).contains("c == 1 or redis.call('TTL', KEYS[1]) < 0");
        assertThat(lua).contains("return c");
    }

    @Test
    void 验证码脚本应覆盖通过过期锁定三个分支() throws IOException {
        String lua = scripts.verifySmsCode().getScriptAsString();

        assertThat(scripts.verifySmsCode().getResultType()).isEqualTo(Long.class);
        // 验证码与失败计数分别用 KEYS[1]/KEYS[2]，用户输入与上限分别用 ARGV[1]/ARGV[3]
        assertThat(lua).contains("KEYS[1]").contains("KEYS[2]");
        assertThat(lua).contains("ARGV[1]").contains("ARGV[2]").contains("ARGV[3]");
        assertThat(lua).contains("return -1");   // 验证码不存在/过期
        assertThat(lua).contains("return -2");   // 失败次数达到上限
        assertThat(lua).contains("return 0");    // 校验通过
        assertThat(lua).contains("redis.call('INCR', KEYS[2])");
    }
}

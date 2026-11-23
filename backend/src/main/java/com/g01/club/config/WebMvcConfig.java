package com.g01.club.config;

import com.alibaba.ttl.threadpool.TtlExecutors;
import com.g01.club.security.JwtInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置：JWT 拦截器与白名单 + MVC 异步执行器（TTL 包装）。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    public WebMvcConfig(JwtInterceptor jwtInterceptor) {
        this.jwtInterceptor = jwtInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/register",
                        "/api/auth/register/reviewer",
                        // 忘记密码：手机验证码（匿名可访问）
                        "/api/auth/sms/send",
                        "/api/auth/password/reset",
                        "/api/health",
                        "/api/health/**",
                        // 注册页需要社团下拉；该接口只返回 id/名称/类别，不含敏感信息
                        "/api/clubs/options",
                        "/v3/api-docs/**",
                        "/v3/api-docs",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/doc.html",
                        "/webjars/**",
                        "/favicon.ico",
                        "/error"
                );
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.setUseTrailingSlashMatch(true);
    }

    /**
     * MVC 异步（StreamingResponseBody / Callable / DeferredResult）专用线程池。
     *
     * <p><b>为什么要包一层 TtlExecutors</b>：TransmittableThreadLocal 不会自动传递，
     * 只有任务被 TtlRunnable 包装、或线程池被 TtlExecutors 包装、或挂了 TtlAgent 时才生效。
     * Spring MVC 默认的异步执行器是普通 ThreadPoolTaskExecutor，子线程里 UserContext 是空的，
     * 所以这里把执行器交给 TTL 包装，登录态（UserContext）就能自动带到异步线程。
     *
     * <p>注意：以后如果再用 {@code @Async}，它的执行器也要同样包一层，否则同样丢上下文。
     */
    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("g01-async-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();

        configurer.setTaskExecutor(new TaskExecutorAdapter(TtlExecutors.getTtlExecutor(executor)));
        // 导出大文件可能较慢，异步超时放宽到 2 分钟
        configurer.setDefaultTimeout(120_000);
    }
}

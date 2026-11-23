package com.g01.club.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.g01.club.common.Result;
import com.g01.club.common.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * JWT 鉴权拦截器：
 * 1) 校验 Authorization: Bearer <token>，失败返回 40100；
 * 2) 校验 token 版本（密码重置后旧 token 立即失效）；
 * 3) 解析成功后写入 UserContext；
 * 4) 按 @RequireRole 做接口级角色校验，失败返回 40300。
 * 说明：这里只做"角色级"粗粒度校验，数据范围（本人/所指导社团）由 Service 层校验。
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(JwtInterceptor.class);

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    private final TokenVersionStore tokenVersionStore;

    public JwtInterceptor(JwtUtil jwtUtil, ObjectMapper objectMapper, TokenVersionStore tokenVersionStore) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
        this.tokenVersionStore = tokenVersionStore;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        String header = request.getHeader("Authorization");
        String token = null;
        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7).trim();
        }
        if (token == null || token.isEmpty()) {
            writeJson(response, ResultCode.UNAUTHORIZED.getCode(), "未登录或登录已过期，请重新登录");
            return false;
        }

        LoginUser user = jwtUtil.parse(token);
        if (user == null) {
            writeJson(response, ResultCode.UNAUTHORIZED.getCode(), "登录已过期，请重新登录");
            return false;
        }
        if (invalidatedByPasswordReset(user)) {
            writeJson(response, ResultCode.UNAUTHORIZED.getCode(), "密码已重置，请重新登录");
            return false;
        }
        UserContext.set(user);

        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null && !requireRole.anonymous()) {
            boolean allowed = Arrays.asList(requireRole.value()).contains(user.getRole());
            if (!allowed) {
                log.warn("权限不足 userId={} role={} uri={}", user.getId(), user.getRole(), request.getRequestURI());
                writeJson(response, ResultCode.FORBIDDEN.getCode(), "无权限访问该资源");
                return false;
            }
        }
        return true;
    }

    /**
     * 密码重置后，所有在重置前签发的 token 立即失效（单点"踢下线"）。
     *
     * <p>JWT 本身无状态，不能逐个撤销，这里用 Redis 维护每个用户的 token 版本号：
     * 登录时把版本写进 token，重置密码后版本 +1，旧 token 的版本低于当前版本即拒绝。
     * 与"记录改密时间戳再比较 iat"相比没有秒级精度窗口，改密后新登录的 token 立即生效。
     *
     * <p>Redis 不可用时按版本 0 处理（fail-open）：缓存故障不应导致全站登录不可用；
     * 此时仅退化为"旧 token 仍有效"，与改造前行为一致。
     */
    private boolean invalidatedByPasswordReset(LoginUser user) {
        if (user.getId() == null) {
            return false;
        }
        long tokenVersion = user.getTokenVersion() == null ? 0L : user.getTokenVersion();
        return tokenVersion < tokenVersionStore.current(user.getId());
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private void writeJson(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
        response.getWriter().flush();
    }
}

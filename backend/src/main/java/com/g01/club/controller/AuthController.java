package com.g01.club.controller;

import com.g01.club.common.Result;
import com.g01.club.dto.LoginDTO;
import com.g01.club.dto.PasswordDTO;
import com.g01.club.dto.ProfileDTO;
import com.g01.club.dto.RegisterDTO;
import com.g01.club.dto.ResetPasswordDTO;
import com.g01.club.dto.SmsCodeDTO;
import com.g01.club.dto.ReviewerRegisterDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.AuthService;
import com.g01.club.service.PasswordResetService;
import com.g01.club.vo.LoginVO;
import com.g01.club.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "01-认证与用户信息")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    @Operation(summary = "学生注册")
    @RequireRole(value = {}, anonymous = true)
    @PostMapping("/register")
    public Result<UserVO> register(@Valid @RequestBody RegisterDTO dto) {
        return Result.ok(authService.register(dto), "注册成功");
    }

    @Operation(summary = "审核员注册（需管理员审核）",
            description = "注册后状态为「待审核」，管理员审批通过后才能登录；老师无需填写学号")
    @RequireRole(value = {}, anonymous = true)
    @PostMapping("/register/reviewer")
    public Result<UserVO> registerReviewer(@Valid @RequestBody ReviewerRegisterDTO dto) {
        return Result.ok(authService.registerReviewer(dto), "注册申请已提交，请等待管理员审核");
    }

    @Operation(summary = "登录", description = "返回 { token, userInfo }")
    @RequireRole(value = {}, anonymous = true)
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.ok(authService.login(dto), "登录成功");
    }

    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok(null, "已退出登录");
    }

    @Operation(summary = "当前登录用户信息与权限")
    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(authService.me());
    }

    @Operation(summary = "修改密码")
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody PasswordDTO dto) {
        authService.changePassword(dto);
        return Result.ok(null, "密码修改成功");
    }

    @Operation(summary = "发送重置密码短信验证码",
            description = "校验用户名与手机号后发送 6 位验证码；60 秒内不可重复发送；"
                    + "同一 IP 每分钟最多 5 次（可用 SMS_IP_LIMIT_PER_MINUTE 调整）；"
                    + "未接入真实短信通道时（g01.sms.provider=log 且 debug=true）会把验证码放在 data.devCode 返回，便于演示")
    @RequireRole(value = {}, anonymous = true)
    @PostMapping("/sms/send")
    public Result<Map<String, Object>> sendResetCode(@Valid @RequestBody SmsCodeDTO dto,
                                                     HttpServletRequest request) {
        String devCode = passwordResetService.sendResetCode(dto, clientIp(request));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sent", true);
        data.put("ttlSeconds", 300);
        if (devCode != null) {
            data.put("devCode", devCode);
        }
        return Result.ok(data, "验证码已发送");
    }

    @Operation(summary = "通过手机验证码重置密码",
            description = "入参 {username, phone, code, newPassword}；验证码一次性，错误超过 5 次需重新获取")
    @RequireRole(value = {}, anonymous = true)
    @PostMapping("/password/reset")
    public Result<Void> resetPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        passwordResetService.resetPassword(dto);
        return Result.ok(null, "密码重置成功，请用新密码登录");
    }

    @Operation(summary = "修改个人资料", description = "仅允许修改姓名、手机号、邮箱")
    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody ProfileDTO dto) {
        return Result.ok(authService.updateProfile(dto), "资料已更新");
    }

    /**
     * 取真实客户端 IP：Nginx 会重写 X-Real-IP（见 frontend/nginx.conf），
     * 直连/开发代理时回落 X-Forwarded-For 首跳，最后用 remoteAddr 兜底。
     */
    private String clientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                ip = forwarded.split(",")[0];
            }
        }
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        }
        ip = ip.trim();
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }
}

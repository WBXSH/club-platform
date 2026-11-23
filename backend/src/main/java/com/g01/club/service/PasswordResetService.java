package com.g01.club.service;

import com.g01.club.dto.ResetPasswordDTO;
import com.g01.club.dto.SmsCodeDTO;

/**
 * 忘记密码：手机号 + 短信验证码重置。
 */
public interface PasswordResetService {

    /**
     * 生成并发送验证码。
     *
     * @param dto      用户名 + 手机号
     * @param clientIp 调用方 IP，用于「同一 IP 每分钟最多 N 次」的防刷限流
     * @return 调试模式下返回明文验证码（便于联调），生产模式返回 null
     */
    String sendResetCode(SmsCodeDTO dto, String clientIp);

    /** 校验验证码并重置密码 */
    void resetPassword(ResetPasswordDTO dto);
}

package com.g01.club.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发送重置密码短信验证码。
 *
 * <p>同时校验「用户名 + 手机号」：sys_user.phone 没有唯一约束，只凭手机号无法确定唯一账号。
 */
@Data
@Schema(description = "发送重置密码验证码入参")
public class SmsCodeDTO {

    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名长度不能超过 50")
    private String username;

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;
}

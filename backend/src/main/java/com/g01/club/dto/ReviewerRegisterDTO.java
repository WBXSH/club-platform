package com.g01.club.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 审核员（指导老师）自助注册入参。
 * 老师没有学号，因此不含 studentNo；注册后状态为「待审核」，需管理员审批才能登录。
 */
@Data
@Schema(description = "审核员注册入参")
public class ReviewerRegisterDTO {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 4, max = 50, message = "用户名长度 4-50 位")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "用户名只能包含字母、数字与下划线")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 32, message = "密码长度 6-32 位")
    private String password;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名长度不能超过 50")
    private String realName;

    @NotNull(message = "拟指导社团不能为空")
    @Schema(description = "拟指导社团 ID")
    private Long clubId;

    @Size(max = 20)
    private String phone;

    @Email(message = "邮箱格式不正确")
    @Size(max = 100)
    private String email;
}

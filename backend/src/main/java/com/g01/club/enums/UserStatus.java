package com.g01.club.enums;

/**
 * 用户账号状态。
 *
 * <p>复用 sys_user.status（TINYINT），不新增字段：
 * 0 禁用 / 1 启用 / 2 待审核（仅审核员自助注册后处于该状态，管理员审核通过才置为 1）。
 */
public enum UserStatus {

    DISABLED(0, "已禁用"),
    ACTIVE(1, "已启用"),
    PENDING(2, "待审核");

    private final int code;
    private final String label;

    UserStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static String labelOf(Integer code) {
        if (code == null) {
            return "未知";
        }
        for (UserStatus status : values()) {
            if (status.code == code) {
                return status.label;
            }
        }
        return "未知";
    }

    public static boolean isActive(Integer code) {
        return code != null && code == ACTIVE.code;
    }
}

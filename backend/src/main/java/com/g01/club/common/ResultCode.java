package com.g01.club.common;

/**
 * 统一错误码
 */
public enum ResultCode {

    SUCCESS(200, "success"),
    PARAM_ERROR(40001, "参数校验失败"),
    UNAUTHORIZED(40100, "未登录或登录已过期"),
    USER_SAVE_ERROR(40101, "用户记录新增失败"),
    FORBIDDEN(40300, "无权限访问"),
    NOT_FOUND(40400, "资源不存在"),
    STATUS_CONFLICT(40900, "状态冲突"),
    CONCURRENT_CONFLICT(40901, "操作冲突，请刷新后重试"),
    FUND_EXCEED(42200, "经费超额"),
    SYSTEM_ERROR(50000, "系统异常");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}

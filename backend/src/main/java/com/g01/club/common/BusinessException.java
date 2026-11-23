package com.g01.club.common;

/**
 * 业务异常：由 Service 层抛出，GlobalExceptionHandler 转成统一响应
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.code = resultCode.getCode();
    }

    public BusinessException(ResultCode resultCode, String message) {
        super(message);
        this.code = resultCode.getCode();
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(ResultCode.FORBIDDEN, message);
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(ResultCode.NOT_FOUND, message);
    }

    public static BusinessException statusConflict(String message) {
        return new BusinessException(ResultCode.STATUS_CONFLICT, message);
    }

    public static BusinessException concurrent(String message) {
        return new BusinessException(ResultCode.CONCURRENT_CONFLICT, message);
    }

    public static BusinessException paramError(String message) {
        return new BusinessException(ResultCode.PARAM_ERROR, message);
    }
}

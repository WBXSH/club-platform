package com.g01.club.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.UUID;

/**
 * 全局异常处理：业务异常 → 对应 code；参数校验 → 40001；唯一键冲突 → 40901；其余 → 50000
 * 响应体不含堆栈，堆栈只进日志（带 traceId）。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException ex, HttpServletRequest request) {
        log.warn("业务异常 uri={} code={} msg={}", request.getRequestURI(), ex.getCode(), ex.getMessage());
        return Result.fail(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException ex) {
        String msg = firstFieldError(ex.getBindingResult().getFieldError());
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException ex) {
        String msg = firstFieldError(ex.getBindingResult().getFieldError());
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public Result<Void> handleBadRequest(Exception ex) {
        log.warn("请求参数异常: {}", ex.getMessage());
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), "请求参数格式不正确");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicate(DuplicateKeyException ex) {
        log.warn("唯一键冲突: {}", ex.getMessage());
        return Result.fail(ResultCode.CONCURRENT_CONFLICT.getCode(), "数据已存在或操作冲突，请刷新后重试");
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public Result<Void> handleNotFound(NoHandlerFoundException ex) {
        return Result.fail(ResultCode.NOT_FOUND.getCode(), "接口不存在");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), "请求方法不支持: " + ex.getMethod());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUploadSize(MaxUploadSizeExceededException ex) {
        log.warn("上传文件超过限制: {}", ex.getMessage());
        return Result.fail(ResultCode.PARAM_ERROR.getCode(), "文件大小超过限制（单文件最大 20MB）");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception ex, HttpServletRequest request) {
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        log.error("系统异常 traceId={} uri={}", traceId, request.getRequestURI(), ex);
        return Result.fail(ResultCode.SYSTEM_ERROR.getCode(), "系统异常，请联系管理员（traceId=" + traceId + "）");
    }

    private String firstFieldError(FieldError fieldError) {
        if (fieldError == null) {
            return ResultCode.PARAM_ERROR.getMessage();
        }
        return fieldError.getField() + ": " + fieldError.getDefaultMessage();
    }
}

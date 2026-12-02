package com.zheng.recipe.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * @className GlobalExceptionHandler
 * @description 把各类异常统一转换成 Result 返回体
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** 参数校验失败（MethodArgumentNotValidException 是 BindException 的子类） */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String message = fieldError == null ? "参数不正确" : fieldError.getDefaultMessage();
        return Result.fail(Result.CODE_BIZ_ERROR, message);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUploadSize(MaxUploadSizeExceededException e) {
        return Result.fail(Result.CODE_BIZ_ERROR, "文件太大了，请压缩后再上传");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        log.error("未处理的系统异常", e);
        return Result.fail(Result.CODE_SYSTEM_ERROR, "系统开小差了，请稍后再试");
    }
}

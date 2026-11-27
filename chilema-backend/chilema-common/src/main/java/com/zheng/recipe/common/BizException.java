package com.zheng.recipe.common;

import lombok.Getter;

/**
 * @className BizException
 * @description 业务校验不通过时抛出，message 会直接展示给小程序用户
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(String message) {
        this(Result.CODE_BIZ_ERROR, message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }
}

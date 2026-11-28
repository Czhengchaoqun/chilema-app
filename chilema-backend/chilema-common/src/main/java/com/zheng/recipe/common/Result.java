package com.zheng.recipe.common;

import lombok.Data;

/**
 * @className Result
 * @description 统一接口返回体，code=0 表示成功
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class Result<T> {

    public static final int CODE_SUCCESS = 0;
    public static final int CODE_BIZ_ERROR = 400;
    public static final int CODE_UNAUTHORIZED = 401;

    /** 要找的内容不存在或已经进不去了（例如饭局被发起人解散），小程序据此换成专门的提示页，而不是弹一句普通的报错 */
    public static final int CODE_NOT_FOUND = 404;
    public static final int CODE_SYSTEM_ERROR = 500;

    private int code;

    private String message;

    private T data;

    public static <T> Result<T> ok(T data) {
        Result<T> result = new Result<>();
        result.setCode(CODE_SUCCESS);
        result.setMessage("ok");
        result.setData(data);
        return result;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }
}

package com.zheng.recipe.common;

/**
 * @className UserContext
 * @description 保存当前请求的登录用户 ID，供业务层获取操作人
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
public final class UserContext {

    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId) {
        USER_ID.set(userId);
    }

    public static Long currentUserId() {
        Long userId = USER_ID.get();
        if (userId == null) {
            throw new BizException(Result.CODE_UNAUTHORIZED, "请先登录");
        }
        return userId;
    }

    public static void clear() {
        USER_ID.remove();
    }
}

package com.zheng.recipe.admin.config;

import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.Result;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Set;

/**
 * @className AdminContext
 * @description 保存当前请求的管理员身份和权限，供业务层和操作日志使用
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
public final class AdminContext {

    private static final ThreadLocal<Current> CURRENT = new ThreadLocal<>();

    private AdminContext() {
    }

    public static void set(Current current) {
        CURRENT.set(current);
    }

    public static Current get() {
        Current current = CURRENT.get();
        if (current == null) {
            throw new BizException(Result.CODE_UNAUTHORIZED, "请先登录管理后台");
        }
        return current;
    }

    public static void clear() {
        CURRENT.remove();
    }

    /**
     * @className Current
     * @description 当前请求的管理员身份
     * @author zhengchaoqun
     * @date 2026/11/27 16:17
     */
    @Getter
    @AllArgsConstructor
    public static class Current {

        private final Long adminId;

        private final String username;

        private final Set<String> permissions;

        private final String ip;

        private final String token;
    }
}

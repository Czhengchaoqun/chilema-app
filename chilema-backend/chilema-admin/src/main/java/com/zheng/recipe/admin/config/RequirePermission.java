package com.zheng.recipe.admin.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @className RequirePermission
 * @description 标注在后台接口上，声明调用它需要的权限码；没有标注的接口登录即可访问
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** 需要的权限码，取值见 AdminPermission */
    String value();
}

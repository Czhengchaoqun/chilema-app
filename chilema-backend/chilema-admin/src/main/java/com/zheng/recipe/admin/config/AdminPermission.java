package com.zheng.recipe.admin.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * @className AdminPermission
 * @description 管理后台的权限码，一个权限码对应左侧菜单的一个页面及其接口
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
public final class AdminPermission {

    private AdminPermission() {
    }

    /** 拥有全部权限，只用于内置的超级管理员角色 */
    public static final String ALL = "*";

    public static final String DASHBOARD = "dashboard";
    public static final String RECIPE = "recipe";
    public static final String REPORT = "report";
    public static final String IMAGE = "image";
    public static final String MEAL = "meal";
    public static final String WX_USER = "wx_user";
    public static final String FEEDBACK = "feedback";
    public static final String ADMIN_USER = "admin_user";
    public static final String ADMIN_ROLE = "admin_role";
    public static final String ADMIN_LOG = "admin_log";

    /** 可以分配给角色的全部权限码，顺序与左侧菜单一致 */
    public static final List<String> CODES = Collections.unmodifiableList(Arrays.asList(
            DASHBOARD, RECIPE, REPORT, IMAGE, MEAL, WX_USER, FEEDBACK, ADMIN_USER, ADMIN_ROLE, ADMIN_LOG));
}

package com.zheng.recipe.admin.dto;

import lombok.Data;

/**
 * @className AdminLoginRequest
 * @description 管理后台登录入参
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminLoginRequest {

    private String username;

    private String password;
}

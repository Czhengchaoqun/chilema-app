package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className LoginVO
 * @description 登录结果：token 与当前用户信息
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class LoginVO {

    private String token;

    private UserVO user;
}

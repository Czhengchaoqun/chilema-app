package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className LoginRequest
 * @description 小程序登录入参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class LoginRequest {

    /** wx.login 拿到的临时登录凭证 */
    private String code;

    /** 仅 mock 登录模式生效：模拟的用户标识 */
    private String mockUser;
}

package com.zheng.recipe.admin.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * @className PasswordChangeRequest
 * @description 管理员修改自己密码的入参
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class PasswordChangeRequest {

    @NotBlank(message = "请输入当前密码")
    private String oldPassword;

    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 64, message = "新密码长度需在 6 到 64 位之间")
    private String newPassword;
}

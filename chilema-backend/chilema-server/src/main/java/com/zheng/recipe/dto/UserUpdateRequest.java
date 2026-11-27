package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.Size;

/**
 * @className UserUpdateRequest
 * @description 修改昵称、头像入参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class UserUpdateRequest {

    @Size(max = 20, message = "昵称最多 20 个字")
    private String nickname;

    private String avatarUrl;
}

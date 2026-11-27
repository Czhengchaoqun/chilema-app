package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className UserVO
 * @description 对外展示的用户信息
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class UserVO {

    private Long id;

    private String nickname;

    private String avatarUrl;
}

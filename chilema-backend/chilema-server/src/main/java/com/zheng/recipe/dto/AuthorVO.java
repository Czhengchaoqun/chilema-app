package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className AuthorVO
 * @description 广场上搜用户时的一条结果：在广场有公开菜谱的用户
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@Data
public class AuthorVO {

    private Long id;

    private String nickname;

    private String avatarUrl;

    /** 这个人公开在广场上的菜谱数 */
    private long recipeCount;
}

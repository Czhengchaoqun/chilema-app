package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className StepDTO
 * @description 菜谱中的一个做法步骤
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class StepDTO {

    private String text;

    private String imageUrl;
}

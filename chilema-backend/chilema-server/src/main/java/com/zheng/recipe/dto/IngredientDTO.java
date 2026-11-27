package com.zheng.recipe.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.Data;

/**
 * @className IngredientDTO
 * @description 菜谱中的一项食材
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class IngredientDTO {

    @JsonPropertyDescription("食材名称，如：鸡蛋")
    private String name;

    @JsonPropertyDescription("用量，如：2 个、适量；原文没写则为空字符串")
    private String amount;
}

package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

/**
 * @className OrderItemRequest
 * @description 点菜入参：把自己对某道菜的份数设置为指定值，0 表示取消
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class OrderItemRequest {

    @NotNull(message = "缺少菜品")
    private Long recipeId;

    @NotNull(message = "缺少份数")
    @Min(value = 0, message = "份数不能小于 0")
    @Max(value = 99, message = "份数最多 99")
    private Integer quantity;
}

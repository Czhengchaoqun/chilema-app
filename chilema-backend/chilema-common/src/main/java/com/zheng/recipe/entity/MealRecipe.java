package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * @className MealRecipe
 * @description 饭局可点的菜品范围
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_meal_recipe")
public class MealRecipe {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long mealId;

    private Long recipeId;
}

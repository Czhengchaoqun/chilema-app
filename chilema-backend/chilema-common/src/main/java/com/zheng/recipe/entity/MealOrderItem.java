package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className MealOrderItem
 * @description 某个参与人在饭局中点的一道菜及份数
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_meal_order_item")
public class MealOrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long mealId;

    private Long userId;

    private Long recipeId;

    private Integer quantity;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

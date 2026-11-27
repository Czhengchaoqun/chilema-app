package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className MealMember
 * @description 饭局参与人及其口味备注
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_meal_member")
public class MealMember {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long mealId;

    private Long userId;

    private String remark;

    private LocalDateTime joinTime;
}

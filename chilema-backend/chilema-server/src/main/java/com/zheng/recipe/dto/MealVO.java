package com.zheng.recipe.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className MealVO
 * @description 饭局列表项出参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class MealVO {

    private Long id;

    private String title;

    private String mealTime;

    private String status;

    private String shareCode;

    /** 是否为常用菜单 */
    private boolean standing;

    /** 当前用户是否为发起人 */
    private boolean owner;

    private String ownerName;

    private int memberCount;

    /** 所有人已点的总份数 */
    private int totalCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;
}

package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminMealVO
 * @description 管理后台的饭局列表项
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminMealVO {

    private Long id;

    private String title;

    /** 是否为常用菜单（长期有效、菜单是主人的全部菜谱），不是的话就是普通饭局 */
    private boolean standing;

    private String mealTime;

    private String remark;

    private String status;

    private Long ownerId;

    private String ownerName;

    private long memberCount;

    /** 所有人已点的总份数 */
    private long totalCount;

    private LocalDateTime createTime;
}

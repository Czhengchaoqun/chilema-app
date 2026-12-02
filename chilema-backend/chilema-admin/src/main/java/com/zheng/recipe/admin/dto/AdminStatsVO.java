package com.zheng.recipe.admin.dto;

import lombok.Data;

/**
 * @className AdminStatsVO
 * @description 管理后台首页的待办数量
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminStatsVO {

    private long pendingReports;

    private long pendingRecipes;

    private long reviewImages;

    private long pendingFeedbacks;

    private long publicRecipes;

    private long users;

    private long meals;
}

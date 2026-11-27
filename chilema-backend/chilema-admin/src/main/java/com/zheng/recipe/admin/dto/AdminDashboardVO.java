package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * @className AdminDashboardVO
 * @description 仪表盘出参：待办数量和最近 7 天的新增趋势
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminDashboardVO {

    private AdminStatsVO stats;

    private List<DayCount> trend;

    /**
     * @className DayCount
     * @description 某一天的新增用户数和新增菜谱数
     * @author zhengchaoqun
     * @date 2026/11/27 16:17
     */
    @Data
    public static class DayCount {

        /** 日期，格式 MM-dd */
        private String date;

        private long users;

        private long recipes;
    }
}

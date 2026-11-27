package com.zheng.recipe.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminRecipeVO
 * @description 管理后台的公开菜谱列表项，带完整内容供巡查
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminRecipeVO {

    private Long id;

    private String name;

    private String coverUrl;

    private String category;

    /** 食材、步骤的 JSON 原文，由后台页面解析展示 */
    private String ingredients;

    private String steps;

    private String remark;

    private Long authorId;

    private String authorName;

    private Integer auditStatus;

    private String auditRemark;

    private Integer forkCount;

    /** 待处理的举报数 */
    private long pendingReports;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime updateTime;
}

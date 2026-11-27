package com.zheng.recipe.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminReportVO
 * @description 管理后台的举报列表项
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminReportVO {

    private Long id;

    private Long recipeId;

    private String recipeName;

    /** 被举报菜谱当前的审核状态，菜谱已删除时为空 */
    private Integer recipeAuditStatus;

    private String reporterName;

    private String reason;

    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;
}

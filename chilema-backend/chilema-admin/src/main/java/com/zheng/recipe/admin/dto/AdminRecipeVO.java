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

    /** 成品图的 JSON 原文（地址数组），第一张就是封面 */
    private String images;

    /** 做菜视频的地址，没有视频时为空 */
    private String videoUrl;

    private String remark;

    private Long authorId;

    private String authorName;

    private Integer auditStatus;

    private String auditRemark;

    private Integer forkCount;

    /** 被收藏的次数 */
    private Integer favoriteCount;

    /** 适合哪一餐，数据库里的原文，形如 ",早餐,晚餐,"，由后台页面拆开展示 */
    private String mealTypes;

    /** 改编自别人的菜谱时，原作者的昵称 */
    private String sourceAuthor;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;

    /** 待处理的举报数 */
    private long pendingReports;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime updateTime;
}

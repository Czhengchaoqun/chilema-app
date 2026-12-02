package com.zheng.recipe.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @className RecipeVO
 * @description 菜谱详情出参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class RecipeVO {

    private Long id;

    private String name;

    private String coverUrl;

    /** 成品图，第一张是封面。只在详情里返回 */
    private List<String> images;

    /** 适合哪一餐：早餐、午餐、晚餐，可以有多个 */
    private List<String> mealTypes;

    /** 所有食材的名称，用空格连在一起。只在列表里返回，供小程序在"我的菜谱"里按食材搜索 */
    private String ingredientNames;

    private String category;

    private List<IngredientDTO> ingredients;

    private List<StepDTO> steps;

    /** 食材种数和步骤数。列表接口不返回食材、步骤的具体内容，只给这两个数用于展示摘要 */
    private int ingredientCount;

    private int stepCount;

    private String remark;

    /** 是否已公开到广场 */
    private boolean publicFlag;

    /** 被别人复制到自己菜谱的次数 */
    private int forkCount;

    /** 被收藏的次数 */
    private int favoriteCount;

    /** 当前用户是否已收藏 */
    private boolean favorited;

    /** 公开审核状态：0-正常 1-待人工审核 2-已被下架 */
    private int auditStatus;

    private String auditRemark;

    /** 作者昵称、头像，查看别人的菜谱时展示 */
    private Long authorId;

    private String authorName;

    private String authorAvatar;

    /** 复制自别人的菜谱时，来源菜谱 ID 和原作者昵称 */
    private Long sourceRecipeId;

    private String sourceAuthor;

    /** 从哪个平台导入的，例如"小红书"。自己录入的为空 */
    private String importSource;

    /** 导入或识别时的原文。只在详情里、且是自己的菜谱时返回 */
    private String sourceText;

    /** 成品图、步骤图里是否还有从其他平台导入的图片。有的话不能公开到广场 */
    private boolean importedImage;

    /** 做菜视频的地址，没有视频时为空。只在详情里返回 */
    private String videoUrl;

    /** 是否是当前用户自己的菜谱，决定小程序是否展示编辑入口 */
    private boolean mine;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime updateTime;
}

package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * @className RecipeSaveRequest
 * @description 新增或修改菜谱入参，只有菜名必填以支持极简快速录入
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class RecipeSaveRequest {

    /** 为空表示新增，否则为修改 */
    private Long id;

    @NotBlank(message = "请填写菜名")
    @Size(max = 30, message = "菜名最多 30 个字")
    private String name;

    /** 封面图。传了 images 时以 images 的第一张为准，这个字段只在没传 images 时使用 */
    private String coverUrl;

    /** 成品图，第一张作为封面 */
    @Size(max = 9, message = "成品图最多 9 张")
    private List<@Size(max = 512, message = "图片地址过长") String> images;

    /** 适合哪一餐：早餐、午餐、晚餐，可以多选。不传表示不修改 */
    @Size(max = 3, message = "用餐时段选择有误")
    private List<String> mealTypes;

    @Size(max = 10, message = "分类最多 10 个字")
    private String category;

    @Size(max = 50, message = "食材最多 50 项")
    private List<IngredientDTO> ingredients;

    @Size(max = 50, message = "步骤最多 50 步")
    private List<StepDTO> steps;

    @Size(max = 500, message = "备注最多 500 个字")
    private String remark;

    /** 从哪个平台导入的，例如"小红书"。自己录入的不传 */
    @Size(max = 32, message = "来源平台过长")
    private String importSource;

    /** 导入或识别时的原文，供以后核对。不传表示不修改 */
    @Size(max = 5000, message = "原文最多 5000 个字")
    private String sourceText;

    /** 做菜视频的地址，先用视频上传接口传好再填到这里。不传表示不修改，传空串表示去掉视频 */
    @Size(max = 512, message = "视频地址过长")
    private String videoUrl;

    /** 是否公开到广场，不传按不公开处理 */
    private Boolean publicFlag;
}

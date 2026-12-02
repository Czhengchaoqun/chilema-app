package com.zheng.recipe.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * @className RecipeImportVO
 * @description 从外部分享链接导入的菜谱草稿：在识别草稿的基础上带上已转存好的图片，回填到录入表单由用户确认后再保存
 * @author zhengchaoqun
 * @date 2026/11/30 15:44
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RecipeImportVO extends RecipeDraft {

    /** 已经转存到本服务的成品图地址，第一张作为封面 */
    private List<String> images;

    /** 每一步的步骤图地址，和 steps 一一对应，这一步没有图时是空串。从截图里取出了照片、或链接导入时把配图分到了步骤上才有 */
    private List<String> stepImages;

    /** 已经转存到本服务的视频地址。笔记是视频笔记并且转存成功了才有 */
    private String videoUrl;

    /** 来源平台，例如"小红书" */
    private String importSource;

    /** 笔记的标题和正文原文，保存菜谱时一并存下，供以后核对 */
    private String sourceText;
}

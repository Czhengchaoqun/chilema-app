package com.zheng.recipe.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.Data;

import java.util.List;

/**
 * @className RecipeDraft
 * @description AI 从文本或图片中识别出的菜谱草稿，回填到录入表单由用户确认后再保存
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class RecipeDraft {

    @JsonPropertyDescription("菜名；如果内容不是菜谱则为空字符串")
    private String name;

    @JsonPropertyDescription("分类，只能是：荤菜、素菜、汤羹、主食、凉菜、甜品、饮品、其他")
    private String category;

    @JsonPropertyDescription("食材清单，包含主料、辅料和调料")
    private List<IngredientDTO> ingredients;

    @JsonPropertyDescription("做法步骤，按顺序每步一条，不带序号")
    private List<String> steps;

    @JsonPropertyDescription("小贴士等补充说明，没有则为空字符串")
    private String remark;

    @JsonPropertyDescription("成品图的照片编号。图片上没有标编号、或没有成品图时为 0")
    private Integer coverPhoto;

    @JsonPropertyDescription("每一步对应的照片编号，和 steps 一一对应；这一步没有照片时为 0。图片上没有标编号时为空")
    private List<Integer> stepPhotos;
}

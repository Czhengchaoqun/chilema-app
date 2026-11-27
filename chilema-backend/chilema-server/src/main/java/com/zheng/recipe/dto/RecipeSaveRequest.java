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

    private String coverUrl;

    @Size(max = 10, message = "分类最多 10 个字")
    private String category;

    @Size(max = 50, message = "食材最多 50 项")
    private List<IngredientDTO> ingredients;

    @Size(max = 50, message = "步骤最多 50 步")
    private List<StepDTO> steps;

    @Size(max = 500, message = "备注最多 500 个字")
    private String remark;

    /** 是否公开到广场，不传按不公开处理 */
    private Boolean publicFlag;
}

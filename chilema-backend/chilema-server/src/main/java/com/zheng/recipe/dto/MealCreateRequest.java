package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * @className MealCreateRequest
 * @description 发起饭局入参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class MealCreateRequest {

    @NotBlank(message = "请填写饭局名称")
    @Size(max = 30, message = "饭局名称最多 30 个字")
    private String title;

    @Size(max = 30, message = "用餐时间最多 30 个字")
    private String mealTime;

    @Size(max = 200, message = "说明最多 200 个字")
    private String remark;

    @NotEmpty(message = "至少选择一道菜")
    @Size(max = 200, message = "一次最多选 200 道菜")
    private List<Long> recipeIds;

    /** 发起时是否已同意接收"好友点菜"提醒 */
    private Boolean subscribed;
}

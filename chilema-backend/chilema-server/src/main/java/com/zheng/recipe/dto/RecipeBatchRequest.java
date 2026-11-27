package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * @className RecipeBatchRequest
 * @description 批量操作自己菜谱的入参
 * @author zhengchaoqun
 * @date 2026/11/27 16:50
 */
@Data
public class RecipeBatchRequest {

    @NotEmpty(message = "请先选择菜谱")
    @Size(max = 100, message = "一次最多操作 100 道菜")
    private List<Long> ids;

    /** publish-公开到广场 unpublish-取消公开 delete-删除 */
    @NotBlank(message = "缺少操作类型")
    private String action;
}

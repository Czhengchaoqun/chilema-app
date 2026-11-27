package com.zheng.recipe.admin.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * @className AdminReasonRequest
 * @description 管理员下架菜谱时填写的原因
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminReasonRequest {

    @NotBlank(message = "请填写下架原因")
    @Size(max = 200, message = "原因最多 200 个字")
    private String reason;
}

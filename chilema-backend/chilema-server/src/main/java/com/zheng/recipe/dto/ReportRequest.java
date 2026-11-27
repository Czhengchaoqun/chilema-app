package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * @className ReportRequest
 * @description 举报公开菜谱入参
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class ReportRequest {

    @NotBlank(message = "请选择举报原因")
    @Size(max = 200, message = "举报原因最多 200 个字")
    private String reason;
}

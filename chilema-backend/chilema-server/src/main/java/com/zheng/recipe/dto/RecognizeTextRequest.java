package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * @className RecognizeTextRequest
 * @description 粘贴文本识别菜谱入参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class RecognizeTextRequest {

    @NotBlank(message = "请先粘贴菜谱文字")
    @Size(max = 5000, message = "文字太长了，最多 5000 字")
    private String text;
}

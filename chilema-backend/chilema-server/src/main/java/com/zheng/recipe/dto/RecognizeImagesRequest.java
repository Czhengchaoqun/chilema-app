package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * @className RecognizeImagesRequest
 * @description 多张截图合并识别成一道菜谱的入参
 * @author zhengchaoqun
 * @date 2026/11/30 18:54
 */
@Data
public class RecognizeImagesRequest {

    /** 小程序一次最多选 4 张，长截图会被切成几段，所以这里按段数限制。每张图是一个 data:image/...;base64,... 形式的字符串。长度上限约等于 2MB 的图片 */
    @NotEmpty(message = "请选择图片")
    @Size(max = 9, message = "一次最多识别 9 张图片")
    private List<@Size(max = 2800000, message = "图片太大了，请选择 2MB 以内的图片") String> images;
}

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

    /** 每张图是一个 data:image/...;base64,... 形式的字符串。长度上限约等于 4.5MB 的图片，长截图比较大 */
    @NotEmpty(message = "请选择图片")
    @Size(max = 10, message = "一次最多识别 10 张图片")
    private List<@Size(max = 6000000, message = "图片太大了，请换小一点的图") String> images;
}

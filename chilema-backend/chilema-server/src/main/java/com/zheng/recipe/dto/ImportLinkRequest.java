package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * @className ImportLinkRequest
 * @description 链接导入入参：用户从别的 App 里"复制链接"得到的整段分享文字，里面带着链接
 * @author zhengchaoqun
 * @date 2026/11/30 15:44
 */
@Data
public class ImportLinkRequest {

    @NotBlank(message = "请先粘贴分享链接")
    @Size(max = 2000, message = "内容太长了，只粘贴分享链接就可以")
    private String text;
}

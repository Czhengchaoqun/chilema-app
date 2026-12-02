package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * @className FeedbackRequest
 * @description 提交意见反馈入参
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@Data
public class FeedbackRequest {

    @NotBlank(message = "请填写反馈内容")
    @Size(max = 500, message = "反馈内容最多 500 个字")
    private String content;

    @Size(max = 50, message = "联系方式最多 50 个字")
    private String contact;

    @Size(max = 3, message = "截图最多 3 张")
    private List<@Size(max = 512, message = "图片地址过长") String> images;
}

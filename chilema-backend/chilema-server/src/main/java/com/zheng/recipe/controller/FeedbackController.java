package com.zheng.recipe.controller;

import com.zheng.recipe.common.Result;
import com.zheng.recipe.dto.FeedbackRequest;
import com.zheng.recipe.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @className FeedbackController
 * @description 意见反馈的提交接口
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;

    @PostMapping
    public Result<Void> submit(@Validated @RequestBody FeedbackRequest request) {
        feedbackService.submit(request);
        return Result.ok();
    }
}

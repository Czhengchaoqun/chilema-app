package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.dto.FeedbackRequest;
import com.zheng.recipe.entity.Feedback;
import com.zheng.recipe.mapper.FeedbackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import static com.zheng.recipe.common.BizConstants.FEEDBACK_PENDING;

/**
 * @className FeedbackService
 * @description 记录用户提交的意见反馈，等管理员在后台查看处理
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@Service
@RequiredArgsConstructor
public class FeedbackService {

    /** 每人每天最多提交几条，防止被拿来刷数据 */
    private static final int MAX_PER_DAY = 20;

    private final FeedbackMapper feedbackMapper;

    public void submit(FeedbackRequest request) {
        Long userId = UserContext.currentUserId();

        // 1. 限制每人每天提交的条数
        Long today = feedbackMapper.selectCount(Wrappers.<Feedback>lambdaQuery()
                .eq(Feedback::getUserId, userId)
                .ge(Feedback::getCreateTime, LocalDate.now().atStartOfDay()));
        if (today >= MAX_PER_DAY) {
            throw new BizException("今天提交的反馈已经很多了，明天再来吧");
        }

        // 2. 整理内容。表情符号是 4 字节字符，有的库表存不了，统一去掉；去掉后没有内容的不收
        String content = clean(request.getContent());
        if (!StringUtils.hasText(content)) {
            throw new BizException("请填写反馈内容");
        }

        // 3. 记录反馈，等管理员在后台处理
        Feedback feedback = new Feedback();
        feedback.setUserId(userId);
        feedback.setContent(content);
        feedback.setContact(clean(request.getContact()));
        feedback.setImages(request.getImages() == null ? "" : request.getImages().stream()
                .filter(StringUtils::hasText).collect(Collectors.joining(",")));
        feedback.setStatus(FEEDBACK_PENDING);
        feedback.setCreateTime(LocalDateTime.now());
        feedbackMapper.insert(feedback);
    }

    private String clean(String text) {
        return (text == null ? "" : text).replaceAll("[\\x{10000}-\\x{10FFFF}]", "").trim();
    }
}

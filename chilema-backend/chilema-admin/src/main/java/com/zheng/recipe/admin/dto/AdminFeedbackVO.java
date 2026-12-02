package com.zheng.recipe.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @className AdminFeedbackVO
 * @description 管理后台的意见反馈列表项
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@Data
public class AdminFeedbackVO {

    private Long id;

    private Long userId;

    private String userName;

    private String content;

    private String contact;

    private List<String> images;

    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;
}

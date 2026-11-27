package com.zheng.recipe.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminImageVO
 * @description 管理后台的图片审核列表项
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminImageVO {

    private Long id;

    private String url;

    private Long userId;

    private String userName;

    private String status;

    private Integer label;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;
}

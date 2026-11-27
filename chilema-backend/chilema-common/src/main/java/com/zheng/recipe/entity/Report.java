package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className Report
 * @description 用户对公开菜谱的一次举报
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
@TableName("t_report")
public class Report {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long recipeId;

    private Long reporterId;

    private String reason;

    /** 0-待处理 1-已处理 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime handleTime;
}

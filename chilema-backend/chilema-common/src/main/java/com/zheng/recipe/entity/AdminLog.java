package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminLog
 * @description 管理员的一次操作记录，用于事后追溯
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
@TableName("t_admin_log")
public class AdminLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long adminId;

    private String adminName;

    private String action;

    private String detail;

    private String ip;

    private LocalDateTime createTime;
}

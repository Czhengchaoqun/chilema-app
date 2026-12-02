package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className Feedback
 * @description 用户在小程序里提交的一条意见反馈
 * @author zhengchaoqun
 * @date 2026/12/02 14:43
 */
@Data
@TableName("t_feedback")
public class Feedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String content;

    /** 用户留的联系方式，可以不填 */
    private String contact;

    /** 截图地址，多张用英文逗号隔开 */
    private String images;

    /** 0-待处理 1-已处理 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime handleTime;
}

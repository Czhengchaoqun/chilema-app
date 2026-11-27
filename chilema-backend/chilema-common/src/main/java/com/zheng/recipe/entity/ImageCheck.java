package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className ImageCheck
 * @description 一张用户上传图片的内容安全检测记录
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
@TableName("t_image_check")
public class ImageCheck {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String url;

    /** 图片在上传目录下的相对路径，用于违规时删除文件 */
    private String relativePath;

    /** 微信异步检测的任务 ID，回调时凭它找到这条记录 */
    private String traceId;

    /** PENDING-检测中 PASS-通过 REVIEW-待人工复核 RISKY-违规已删除 DELETED-管理员删除 */
    private String status;

    /** 微信返回的命中标签 */
    private Integer label;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

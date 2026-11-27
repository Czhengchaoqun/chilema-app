package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className User
 * @description 小程序用户，以微信 openid 作为唯一身份
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String openid;

    private String nickname;

    private String avatarUrl;

    /** 登录凭证，小程序每次请求放在 Authorization 头 */
    private String token;

    /** 0-正常 1-被限制公开内容 */
    private Integer status;

    private LocalDateTime createTime;
}

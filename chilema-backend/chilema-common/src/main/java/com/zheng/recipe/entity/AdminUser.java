package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminUser
 * @description 管理后台的管理员账号
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
@TableName("t_admin_user")
public class AdminUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** 加盐哈希后的密码，格式见 PasswordHasher */
    private String passwordHash;

    private String nickname;

    /** 1-启用 0-停用 */
    private Integer status;

    /** 是否已改过初始密码：0-还在用初始密码 1-已修改 */
    private Integer passwordChanged;

    private LocalDateTime lastLoginTime;

    private LocalDateTime createTime;
}

package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * @className AdminUserRole
 * @description 管理员与角色的关联
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
@TableName("t_admin_user_role")
public class AdminUserRole {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long adminId;

    private Long roleId;
}

package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminRole
 * @description 管理后台角色，一个角色对应一组菜单权限
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
@TableName("t_admin_role")
public class AdminRole {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String remark;

    /** 权限码，逗号分隔；* 表示全部权限 */
    private String permissions;

    /** 1-系统内置，不可删除 */
    private Integer builtin;

    private LocalDateTime createTime;
}

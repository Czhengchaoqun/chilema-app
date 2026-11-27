package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * @className AdminRoleVO
 * @description 角色列表项
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminRoleVO {

    private Long id;

    private String code;

    private String name;

    private String remark;

    private List<String> permissions;

    private boolean builtin;

    /** 正在使用这个角色的管理员人数 */
    private long adminCount;
}

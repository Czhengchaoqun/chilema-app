package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @className AdminAccountVO
 * @description 管理员账号列表项，不包含密码信息
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminAccountVO {

    private Long id;

    private String username;

    private String nickname;

    private Integer status;

    /** 内置的超级管理员账号，不可停用、删除或改角色 */
    private boolean builtin;

    private List<Long> roleIds;

    private List<String> roleNames;

    private Integer passwordChanged;

    private LocalDateTime lastLoginTime;

    private LocalDateTime createTime;
}

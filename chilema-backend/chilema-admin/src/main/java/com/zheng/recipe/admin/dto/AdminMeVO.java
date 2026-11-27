package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * @className AdminMeVO
 * @description 当前登录管理员的资料与权限，后台页面据此渲染左侧菜单
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminMeVO {

    private Long id;

    private String username;

    private String nickname;

    private List<String> roleNames;

    /** 拥有的权限码；包含 * 表示全部 */
    private List<String> permissions;

    /** 是否已改过初始密码，没改时页面会提示 */
    private boolean passwordChanged;
}

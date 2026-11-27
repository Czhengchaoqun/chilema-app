package com.zheng.recipe.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className AdminUserVO
 * @description 管理后台的用户列表项
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
public class AdminUserVO {

    private Long id;

    private String nickname;

    private String avatarUrl;

    private Integer status;

    /** 该用户公开的菜谱数 */
    private long publicRecipes;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
    private LocalDateTime createTime;
}

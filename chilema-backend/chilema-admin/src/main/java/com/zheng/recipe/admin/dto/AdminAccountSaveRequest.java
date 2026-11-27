package com.zheng.recipe.admin.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.NotEmpty;
import java.util.List;

/**
 * @className AdminAccountSaveRequest
 * @description 新增或修改管理员账号的入参
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminAccountSaveRequest {

    /** 为空表示新增 */
    private Long id;

    @Pattern(regexp = "^[a-zA-Z0-9_]{3,20}$", message = "账号只能用 3 到 20 位的字母、数字、下划线")
    private String username;

    @NotBlank(message = "请填写姓名")
    @Size(max = 20, message = "姓名最多 20 个字")
    private String nickname;

    @NotEmpty(message = "至少分配一个角色")
    private List<Long> roleIds;

    /** 1-启用 0-停用，不传按启用处理 */
    private Integer status;
}

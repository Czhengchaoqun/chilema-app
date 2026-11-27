package com.zheng.recipe.admin.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import javax.validation.constraints.NotEmpty;
import java.util.List;

/**
 * @className AdminRoleSaveRequest
 * @description 新增或修改角色的入参
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
public class AdminRoleSaveRequest {

    /** 为空表示新增 */
    private Long id;

    @NotBlank(message = "请填写角色名称")
    @Size(max = 20, message = "角色名称最多 20 个字")
    private String name;

    @Size(max = 100, message = "说明最多 100 个字")
    private String remark;

    @NotEmpty(message = "至少勾选一项权限")
    private List<String> permissions;
}

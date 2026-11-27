package com.zheng.recipe.admin.controller;

import com.zheng.recipe.admin.config.AdminPermission;
import com.zheng.recipe.admin.config.RequirePermission;
import com.zheng.recipe.admin.dto.AdminAccountSaveRequest;
import com.zheng.recipe.admin.dto.AdminAccountVO;
import com.zheng.recipe.admin.dto.AdminRoleSaveRequest;
import com.zheng.recipe.admin.dto.AdminRoleVO;
import com.zheng.recipe.admin.dto.PageVO;
import com.zheng.recipe.admin.service.SystemAdminService;
import com.zheng.recipe.common.Result;
import com.zheng.recipe.entity.AdminLog;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @className SystemAdminController
 * @description 系统管理接口：管理员账号与角色分配、角色与权限、操作日志
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@RestController
@RequestMapping("/admin/api/system")
@RequiredArgsConstructor
public class SystemAdminController {

    private final SystemAdminService systemAdminService;

    @GetMapping("/admins")
    @RequirePermission(AdminPermission.ADMIN_USER)
    public Result<PageVO<AdminAccountVO>> admins(@RequestParam(required = false) String keyword,
                                                 @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(systemAdminService.listAdmins(keyword, page));
    }

    /** 新增或修改管理员并分配角色，请求体带 id 即为修改 */
    @PostMapping("/admins")
    @RequirePermission(AdminPermission.ADMIN_USER)
    public Result<Void> saveAdmin(@Validated @RequestBody AdminAccountSaveRequest request) {
        systemAdminService.saveAdmin(request);
        return Result.ok();
    }

    @PostMapping("/admins/{id}/reset-password")
    @RequirePermission(AdminPermission.ADMIN_USER)
    public Result<Void> resetPassword(@PathVariable Long id) {
        systemAdminService.resetPassword(id);
        return Result.ok();
    }

    @PostMapping("/admins/{id}/delete")
    @RequirePermission(AdminPermission.ADMIN_USER)
    public Result<Void> deleteAdmin(@PathVariable Long id) {
        systemAdminService.deleteAdmin(id);
        return Result.ok();
    }

    /** 角色列表。分配角色时也要用到，所以有管理员管理权限或角色管理权限之一即可查看，这里只要求登录 */
    @GetMapping("/roles")
    public Result<List<AdminRoleVO>> roles() {
        return Result.ok(systemAdminService.listRoles());
    }

    @PostMapping("/roles")
    @RequirePermission(AdminPermission.ADMIN_ROLE)
    public Result<Void> saveRole(@Validated @RequestBody AdminRoleSaveRequest request) {
        systemAdminService.saveRole(request);
        return Result.ok();
    }

    @PostMapping("/roles/{id}/delete")
    @RequirePermission(AdminPermission.ADMIN_ROLE)
    public Result<Void> deleteRole(@PathVariable Long id) {
        systemAdminService.deleteRole(id);
        return Result.ok();
    }

    @GetMapping("/logs")
    @RequirePermission(AdminPermission.ADMIN_LOG)
    public Result<PageVO<AdminLog>> logs(@RequestParam(required = false) String keyword,
                                         @RequestParam(defaultValue = "1") Integer page) {
        return Result.ok(systemAdminService.listLogs(keyword, page));
    }
}

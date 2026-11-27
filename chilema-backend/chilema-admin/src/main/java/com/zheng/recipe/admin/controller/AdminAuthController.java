package com.zheng.recipe.admin.controller;

import com.zheng.recipe.admin.dto.AdminLoginRequest;
import com.zheng.recipe.admin.dto.AdminMeVO;
import com.zheng.recipe.admin.dto.PasswordChangeRequest;
import com.zheng.recipe.admin.service.AdminAuthService;
import com.zheng.recipe.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * @className AdminAuthController
 * @description 管理员登录、退出、查看自己的资料与权限、修改密码
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@RestController
@RequestMapping("/admin/api")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @PostMapping("/login")
    public Result<String> login(@RequestBody AdminLoginRequest request, HttpServletRequest servletRequest) {
        return Result.ok(adminAuthService.login(request.getUsername(), request.getPassword(), servletRequest.getRemoteAddr()));
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        adminAuthService.logout();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<AdminMeVO> me() {
        return Result.ok(adminAuthService.me());
    }

    @PostMapping("/password")
    public Result<Void> changePassword(@Validated @RequestBody PasswordChangeRequest request) {
        adminAuthService.changePassword(request);
        return Result.ok();
    }
}

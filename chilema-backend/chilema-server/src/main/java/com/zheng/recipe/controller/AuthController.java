package com.zheng.recipe.controller;

import com.zheng.recipe.common.Result;
import com.zheng.recipe.dto.LoginRequest;
import com.zheng.recipe.dto.LoginVO;
import com.zheng.recipe.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @className AuthController
 * @description 小程序登录接口，无需 token
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginRequest request) {
        return Result.ok(userService.login(request));
    }
}

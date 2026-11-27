package com.zheng.recipe.controller;

import com.zheng.recipe.common.Result;
import com.zheng.recipe.dto.UserUpdateRequest;
import com.zheng.recipe.dto.UserVO;
import com.zheng.recipe.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @className UserController
 * @description 当前用户资料的查询与修改接口
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(userService.currentUser());
    }

    @PutMapping("/me")
    public Result<UserVO> update(@Validated @RequestBody UserUpdateRequest request) {
        return Result.ok(userService.update(request));
    }
}

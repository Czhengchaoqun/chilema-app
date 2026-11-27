package com.zheng.recipe.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.Result;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * @className AuthInterceptor
 * @description 校验请求头中的登录 token，并把当前用户写入 UserContext
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private static final String HEADER_TOKEN = "Authorization";

    private final UserMapper userMapper;

    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1. 根据 token 查用户
        String token = request.getHeader(HEADER_TOKEN);
        User user = null;
        if (StringUtils.hasText(token)) {
            user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getToken, token));
        }
        // 2. token 缺失或无效：HTTP 仍返回 200，由 body 中的 401 通知小程序重新登录
        if (user == null) {
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(
                    Result.fail(Result.CODE_UNAUTHORIZED, "登录已失效，请重新进入")));
            return false;
        }
        // 3. 记录当前用户
        UserContext.set(user.getId());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 线程会被容器复用，必须清理，避免串号
        UserContext.clear();
    }
}

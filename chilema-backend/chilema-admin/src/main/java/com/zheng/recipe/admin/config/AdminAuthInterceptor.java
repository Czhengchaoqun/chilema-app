package com.zheng.recipe.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.admin.service.AdminAuthService;
import com.zheng.recipe.common.Result;
import com.zheng.recipe.entity.AdminUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;

/**
 * @className AdminAuthInterceptor
 * @description 校验管理后台接口的登录态和权限
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Component
@RequiredArgsConstructor
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String HEADER_TOKEN = "X-Admin-Token";

    private static final int CODE_FORBIDDEN = 403;

    private final AdminAuthService adminAuthService;

    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        // 1. 校验登录态，并确认账号仍然存在且未被停用（停用后已登录的会话立即失效）
        String token = request.getHeader(HEADER_TOKEN);
        AdminUser admin = adminAuthService.resolve(token);
        if (admin == null) {
            writeError(response, Result.CODE_UNAUTHORIZED, "请先登录管理后台");
            return false;
        }

        // 2. 每次请求都重新计算权限，这样调整角色后不用重新登录就能生效
        Set<String> permissions = adminAuthService.permissionsOf(admin.getId());
        if (handler instanceof HandlerMethod) {
            RequirePermission required = ((HandlerMethod) handler).getMethodAnnotation(RequirePermission.class);
            if (required != null && !permissions.contains(AdminPermission.ALL) && !permissions.contains(required.value())) {
                writeError(response, CODE_FORBIDDEN, "你没有这项操作的权限");
                return false;
            }
        }

        // 3. 记录当前管理员
        AdminContext.set(new AdminContext.Current(admin.getId(), admin.getUsername(), permissions, request.getRemoteAddr(), token));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 线程会被容器复用，必须清理，避免串号
        AdminContext.clear();
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
    }
}

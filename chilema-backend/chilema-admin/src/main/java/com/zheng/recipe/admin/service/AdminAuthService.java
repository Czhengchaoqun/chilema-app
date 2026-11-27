package com.zheng.recipe.admin.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zheng.recipe.admin.config.AdminContext;
import com.zheng.recipe.admin.config.PasswordHasher;
import com.zheng.recipe.admin.dto.AdminMeVO;
import com.zheng.recipe.admin.dto.PasswordChangeRequest;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.entity.AdminRole;
import com.zheng.recipe.entity.AdminUser;
import com.zheng.recipe.entity.AdminUserRole;
import com.zheng.recipe.mapper.AdminRoleMapper;
import com.zheng.recipe.mapper.AdminUserMapper;
import com.zheng.recipe.mapper.AdminUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * @className AdminAuthService
 * @description 管理员登录、登录态维护、权限计算和修改密码
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuthService {

    /** 登录态有效期 12 小时 */
    private static final long TOKEN_TTL_MILLIS = 12L * 60 * 60 * 1000;
    /** 同一 IP 在 10 分钟内最多允许输错 5 次，防止暴力猜密码 */
    private static final int MAX_FAILURES = 5;
    private static final long FAILURE_WINDOW_MILLIS = 10L * 60 * 1000;
    private static final int STATUS_ENABLED = 1;

    private final AdminUserMapper adminUserMapper;

    private final AdminRoleMapper adminRoleMapper;

    private final AdminUserRoleMapper adminUserRoleMapper;

    private final AdminLogService adminLogService;

    /** token -> [管理员 ID, 过期时间]。登录态放内存，服务重启后需要重新登录 */
    private final Map<String, long[]> sessions = new ConcurrentHashMap<>();

    /** ip -> [失败次数, 窗口开始时间] */
    private final Map<String, long[]> failures = new ConcurrentHashMap<>();

    public String login(String username, String password, String ip) {
        // 1. 失败次数过多的 IP 暂时拒绝
        long now = System.currentTimeMillis();
        long[] record = failures.get(ip);
        if (record != null && now - record[1] > FAILURE_WINDOW_MILLIS) {
            failures.remove(ip);
            record = null;
        }
        if (record != null && record[0] >= MAX_FAILURES) {
            throw new BizException("尝试次数过多，请 10 分钟后再试");
        }

        // 2. 校验账号密码。账号不存在和密码错误给同样的提示，不泄露哪些账号存在
        AdminUser admin = !StringUtils.hasText(username) ? null
                : adminUserMapper.selectOne(Wrappers.<AdminUser>lambdaQuery().eq(AdminUser::getUsername, username.trim()));
        if (admin == null || !PasswordHasher.matches(password, admin.getPasswordHash())) {
            failures.merge(ip, new long[]{1, now}, (old, fresh) -> new long[]{old[0] + 1, old[1]});
            log.warn("管理后台登录失败, username={}, ip={}", username, ip);
            throw new BizException("账号或密码不正确");
        }
        if (admin.getStatus() == null || admin.getStatus() != STATUS_ENABLED) {
            throw new BizException("账号已被停用，请联系超级管理员");
        }
        failures.remove(ip);

        // 3. 签发登录态，顺便清掉已过期的
        sessions.entrySet().removeIf(e -> e.getValue()[1] < now);
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        sessions.put(token, new long[]{admin.getId(), now + TOKEN_TTL_MILLIS});

        // 4. 记录登录时间和日志
        admin.setLastLoginTime(LocalDateTime.now());
        adminUserMapper.updateById(admin);
        adminLogService.record(admin.getId(), admin.getUsername(), ip, "登录", null);
        return token;
    }

    /**
     * 根据 token 找到仍然有效、未被停用的管理员；无效时返回 null
     */
    public AdminUser resolve(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        long[] session = sessions.get(token);
        if (session == null || session[1] < System.currentTimeMillis()) {
            return null;
        }
        AdminUser admin = adminUserMapper.selectById(session[0]);
        if (admin == null || admin.getStatus() == null || admin.getStatus() != STATUS_ENABLED) {
            return null;
        }
        return admin;
    }

    public Set<String> permissionsOf(Long adminId) {
        List<Long> roleIds = adminUserRoleMapper.selectList(
                        Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getAdminId, adminId))
                .stream().map(AdminUserRole::getRoleId).collect(Collectors.toList());
        if (roleIds.isEmpty()) {
            return Collections.emptySet();
        }
        // 多个角色的权限取并集
        Set<String> permissions = new LinkedHashSet<>();
        for (AdminRole role : adminRoleMapper.selectBatchIds(roleIds)) {
            if (StringUtils.hasText(role.getPermissions())) {
                permissions.addAll(Arrays.asList(role.getPermissions().split(",")));
            }
        }
        return permissions;
    }

    public AdminMeVO me() {
        AdminContext.Current current = AdminContext.get();
        AdminUser admin = adminUserMapper.selectById(current.getAdminId());
        List<Long> roleIds = adminUserRoleMapper.selectList(
                        Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getAdminId, admin.getId()))
                .stream().map(AdminUserRole::getRoleId).collect(Collectors.toList());
        AdminMeVO vo = new AdminMeVO();
        vo.setId(admin.getId());
        vo.setUsername(admin.getUsername());
        vo.setNickname(admin.getNickname());
        vo.setRoleNames(roleIds.isEmpty() ? Collections.<String>emptyList()
                : adminRoleMapper.selectBatchIds(roleIds).stream().map(AdminRole::getName).collect(Collectors.toList()));
        vo.setPermissions(new ArrayList<>(current.getPermissions()));
        vo.setPasswordChanged(admin.getPasswordChanged() != null && admin.getPasswordChanged() == 1);
        return vo;
    }

    public void changePassword(PasswordChangeRequest request) {
        AdminContext.Current current = AdminContext.get();
        AdminUser admin = adminUserMapper.selectById(current.getAdminId());

        // 1. 校验当前密码，新密码不能和当前密码一样
        if (!PasswordHasher.matches(request.getOldPassword(), admin.getPasswordHash())) {
            throw new BizException("当前密码不正确");
        }
        if (request.getNewPassword().equals(request.getOldPassword())) {
            throw new BizException("新密码不能和当前密码相同");
        }

        // 2. 保存新密码
        admin.setPasswordHash(PasswordHasher.hash(request.getNewPassword()));
        admin.setPasswordChanged(1);
        adminUserMapper.updateById(admin);

        // 3. 让这个账号在其他地方的登录失效，当前这次登录保留
        sessions.entrySet().removeIf(e -> e.getValue()[0] == admin.getId() && !e.getKey().equals(current.getToken()));
        adminLogService.record("修改密码", null);
    }

    public void logout() {
        sessions.remove(AdminContext.get().getToken());
    }

    /**
     * 让某个管理员的所有登录立即失效，用于重置密码、停用、删除账号之后
     */
    public void kick(Long adminId) {
        sessions.entrySet().removeIf(e -> e.getValue()[0] == adminId);
    }
}

package com.zheng.recipe.admin.config;

import com.zheng.recipe.entity.AdminRole;
import com.zheng.recipe.entity.AdminUser;
import com.zheng.recipe.entity.AdminUserRole;
import com.zheng.recipe.mapper.AdminRoleMapper;
import com.zheng.recipe.mapper.AdminUserMapper;
import com.zheng.recipe.mapper.AdminUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * @className AdminDataInitializer
 * @description 首次启动时写入内置角色和初始管理员账号
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminDataInitializer implements ApplicationRunner {

    public static final String BUILTIN_USERNAME = "admin";
    public static final String DEFAULT_PASSWORD = "123456";
    public static final String ROLE_SUPER = "super_admin";
    private static final String ROLE_AUDITOR = "auditor";

    private final AdminUserMapper adminUserMapper;

    private final AdminRoleMapper adminRoleMapper;

    private final AdminUserRoleMapper adminUserRoleMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        // 只在库里还没有任何管理员时初始化，之后重启不会重置密码或覆盖已改过的角色
        if (adminUserMapper.selectCount(null) > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();

        // 1. 内置角色：超级管理员拥有全部权限；内容审核员只能处理内容，看不到系统管理
        AdminRole superRole = new AdminRole();
        superRole.setCode(ROLE_SUPER);
        superRole.setName("超级管理员");
        superRole.setRemark("拥有全部权限，不可修改");
        superRole.setPermissions(AdminPermission.ALL);
        superRole.setBuiltin(1);
        superRole.setCreateTime(now);
        adminRoleMapper.insert(superRole);

        AdminRole auditor = new AdminRole();
        auditor.setCode(ROLE_AUDITOR);
        auditor.setName("内容审核员");
        auditor.setRemark("处理举报、审核菜谱和图片");
        auditor.setPermissions(String.join(",", AdminPermission.DASHBOARD, AdminPermission.RECIPE,
                AdminPermission.REPORT, AdminPermission.IMAGE, AdminPermission.MEAL));
        auditor.setBuiltin(1);
        auditor.setCreateTime(now);
        adminRoleMapper.insert(auditor);

        // 2. 初始管理员 admin / 123456。库里存的是哈希，页面会提示尽快修改初始密码
        AdminUser admin = new AdminUser();
        admin.setUsername(BUILTIN_USERNAME);
        admin.setPasswordHash(PasswordHasher.hash(DEFAULT_PASSWORD));
        admin.setNickname("超级管理员");
        admin.setStatus(1);
        admin.setPasswordChanged(0);
        admin.setCreateTime(now);
        adminUserMapper.insert(admin);

        AdminUserRole relation = new AdminUserRole();
        relation.setAdminId(admin.getId());
        relation.setRoleId(superRole.getId());
        adminUserRoleMapper.insert(relation);
        log.info("已初始化管理员账号 {}，请登录后尽快修改初始密码", BUILTIN_USERNAME);
    }
}

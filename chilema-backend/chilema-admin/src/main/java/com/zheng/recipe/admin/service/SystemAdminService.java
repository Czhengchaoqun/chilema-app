package com.zheng.recipe.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zheng.recipe.admin.config.AdminContext;
import com.zheng.recipe.admin.config.AdminDataInitializer;
import com.zheng.recipe.admin.config.AdminPermission;
import com.zheng.recipe.admin.config.PasswordHasher;
import com.zheng.recipe.admin.dto.AdminAccountSaveRequest;
import com.zheng.recipe.admin.dto.AdminAccountVO;
import com.zheng.recipe.admin.dto.AdminRoleSaveRequest;
import com.zheng.recipe.admin.dto.AdminRoleVO;
import com.zheng.recipe.admin.dto.PageVO;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.entity.AdminLog;
import com.zheng.recipe.entity.AdminRole;
import com.zheng.recipe.entity.AdminUser;
import com.zheng.recipe.entity.AdminUserRole;
import com.zheng.recipe.mapper.AdminLogMapper;
import com.zheng.recipe.mapper.AdminRoleMapper;
import com.zheng.recipe.mapper.AdminUserMapper;
import com.zheng.recipe.mapper.AdminUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @className SystemAdminService
 * @description 系统管理：管理员账号的增删改与角色分配、角色及其权限的维护、操作日志查询
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Service
@RequiredArgsConstructor
public class SystemAdminService {

    private static final int PAGE_SIZE = 20;
    private static final int STATUS_ENABLED = 1;
    private static final int STATUS_DISABLED = 0;

    private final AdminUserMapper adminUserMapper;

    private final AdminRoleMapper adminRoleMapper;

    private final AdminUserRoleMapper adminUserRoleMapper;

    private final AdminLogMapper adminLogMapper;

    private final AdminAuthService adminAuthService;

    private final AdminLogService adminLogService;

    // ---------------------------------------------------------------- 管理员

    public PageVO<AdminAccountVO> listAdmins(String keyword, Integer page) {
        // 1. 查账号，可按账号或姓名搜索
        LambdaQueryWrapper<AdminUser> query = Wrappers.<AdminUser>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            query.and(w -> w.like(AdminUser::getUsername, keyword).or().like(AdminUser::getNickname, keyword));
        }
        long total = adminUserMapper.selectCount(query);
        List<AdminUser> admins = adminUserMapper.selectList(query.orderByAsc(AdminUser::getId).last(limit(page)));
        if (admins.isEmpty()) {
            return new PageVO<>(total, Collections.<AdminAccountVO>emptyList());
        }

        // 2. 批量查每个人的角色
        List<AdminUserRole> relations = adminUserRoleMapper.selectList(Wrappers.<AdminUserRole>lambdaQuery()
                .in(AdminUserRole::getAdminId, admins.stream().map(AdminUser::getId).collect(Collectors.toList())));
        Map<Long, List<Long>> roleIdsByAdmin = relations.stream().collect(Collectors.groupingBy(
                AdminUserRole::getAdminId, Collectors.mapping(AdminUserRole::getRoleId, Collectors.toList())));
        Map<Long, AdminRole> roleMap = adminRoleMapper.selectList(null).stream()
                .collect(Collectors.toMap(AdminRole::getId, Function.identity()));

        // 3. 组装，密码哈希不返回
        List<AdminAccountVO> list = new ArrayList<>();
        for (AdminUser admin : admins) {
            List<Long> roleIds = roleIdsByAdmin.getOrDefault(admin.getId(), Collections.<Long>emptyList());
            AdminAccountVO vo = new AdminAccountVO();
            vo.setId(admin.getId());
            vo.setUsername(admin.getUsername());
            vo.setNickname(admin.getNickname());
            vo.setStatus(admin.getStatus());
            vo.setBuiltin(isBuiltin(admin));
            vo.setRoleIds(roleIds);
            vo.setRoleNames(roleIds.stream().filter(roleMap::containsKey)
                    .map(id -> roleMap.get(id).getName()).collect(Collectors.toList()));
            vo.setPasswordChanged(admin.getPasswordChanged());
            vo.setLastLoginTime(admin.getLastLoginTime());
            vo.setCreateTime(admin.getCreateTime());
            list.add(vo);
        }
        return new PageVO<>(total, list);
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveAdmin(AdminAccountSaveRequest request) {
        // 1. 校验所选角色都存在
        Set<Long> roleIds = new LinkedHashSet<>(request.getRoleIds());
        if (adminRoleMapper.selectBatchIds(roleIds).size() != roleIds.size()) {
            throw new BizException("所选角色中有不存在的，请刷新后重试");
        }
        int status = request.getStatus() != null && request.getStatus() == STATUS_DISABLED ? STATUS_DISABLED : STATUS_ENABLED;

        AdminUser admin;
        if (request.getId() == null) {
            // 2. 新增：账号必填且不能重复，初始密码统一为默认密码，首次登录后页面会提示修改
            if (!StringUtils.hasText(request.getUsername())) {
                throw new BizException("请填写账号");
            }
            admin = new AdminUser();
            admin.setUsername(request.getUsername());
            admin.setPasswordHash(PasswordHasher.hash(AdminDataInitializer.DEFAULT_PASSWORD));
            admin.setNickname(request.getNickname().trim());
            admin.setStatus(status);
            admin.setPasswordChanged(0);
            admin.setCreateTime(LocalDateTime.now());
            try {
                adminUserMapper.insert(admin);
            } catch (DuplicateKeyException e) {
                throw new BizException("账号已存在，换一个试试");
            }
            adminLogService.record("新增管理员", admin.getUsername());
        } else {
            // 3. 修改：账号名不可改。内置的超级管理员不能被停用或改角色，自己也不能停用自己，
            //    否则可能出现所有人都进不了系统管理的情况
            admin = requireAdmin(request.getId());
            boolean self = admin.getId().equals(AdminContext.get().getAdminId());
            if (isBuiltin(admin)) {
                status = STATUS_ENABLED;
                roleIds = currentRoleIds(admin.getId());
            } else if (self && status == STATUS_DISABLED) {
                throw new BizException("不能停用自己的账号");
            }
            admin.setNickname(request.getNickname().trim());
            admin.setStatus(status);
            adminUserMapper.updateById(admin);
            adminUserRoleMapper.delete(Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getAdminId, admin.getId()));
            if (status == STATUS_DISABLED) {
                adminAuthService.kick(admin.getId());
            }
            adminLogService.record("修改管理员", admin.getUsername());
        }

        // 4. 保存角色分配
        for (Long roleId : roleIds) {
            AdminUserRole relation = new AdminUserRole();
            relation.setAdminId(admin.getId());
            relation.setRoleId(roleId);
            adminUserRoleMapper.insert(relation);
        }
    }

    public void resetPassword(Long id) {
        // 重置为默认密码，并让对方已有的登录全部失效
        AdminUser admin = requireAdmin(id);
        admin.setPasswordHash(PasswordHasher.hash(AdminDataInitializer.DEFAULT_PASSWORD));
        admin.setPasswordChanged(0);
        adminUserMapper.updateById(admin);
        if (!admin.getId().equals(AdminContext.get().getAdminId())) {
            adminAuthService.kick(admin.getId());
        }
        adminLogService.record("重置管理员密码", admin.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteAdmin(Long id) {
        AdminUser admin = requireAdmin(id);
        if (isBuiltin(admin)) {
            throw new BizException("内置的超级管理员账号不能删除");
        }
        if (admin.getId().equals(AdminContext.get().getAdminId())) {
            throw new BizException("不能删除自己的账号");
        }
        adminUserMapper.deleteById(id);
        adminUserRoleMapper.delete(Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getAdminId, id));
        adminAuthService.kick(id);
        adminLogService.record("删除管理员", admin.getUsername());
    }

    // ---------------------------------------------------------------- 角色

    public List<AdminRoleVO> listRoles() {
        Map<Long, Long> adminCountMap = adminUserRoleMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(AdminUserRole::getRoleId, Collectors.counting()));
        List<AdminRoleVO> list = new ArrayList<>();
        for (AdminRole role : adminRoleMapper.selectList(Wrappers.<AdminRole>lambdaQuery().orderByAsc(AdminRole::getId))) {
            AdminRoleVO vo = new AdminRoleVO();
            vo.setId(role.getId());
            vo.setCode(role.getCode());
            vo.setName(role.getName());
            vo.setRemark(role.getRemark());
            vo.setPermissions(Arrays.asList(role.getPermissions().split(",")));
            vo.setBuiltin(role.getBuiltin() != null && role.getBuiltin() == 1);
            vo.setAdminCount(adminCountMap.getOrDefault(role.getId(), 0L));
            list.add(vo);
        }
        return list;
    }

    public void saveRole(AdminRoleSaveRequest request) {
        // 1. 只接受系统定义的权限码，防止传入"*"给普通角色提权
        List<String> permissions = request.getPermissions().stream().distinct().collect(Collectors.toList());
        if (!AdminPermission.CODES.containsAll(permissions)) {
            throw new BizException("包含无效的权限项");
        }

        AdminRole role;
        if (request.getId() == null) {
            // 2. 新增：角色编码自动生成
            role = new AdminRole();
            role.setCode("role_" + System.currentTimeMillis());
            role.setBuiltin(0);
            role.setCreateTime(LocalDateTime.now());
        } else {
            // 3. 修改：超级管理员角色固定为全部权限，不允许改
            role = requireRole(request.getId());
            if (AdminDataInitializer.ROLE_SUPER.equals(role.getCode())) {
                throw new BizException("超级管理员角色不能修改");
            }
        }
        role.setName(request.getName().trim());
        role.setRemark(request.getRemark());
        role.setPermissions(String.join(",", permissions));
        if (role.getId() == null) {
            adminRoleMapper.insert(role);
            adminLogService.record("新增角色", role.getName());
        } else {
            adminRoleMapper.updateById(role);
            adminLogService.record("修改角色", role.getName());
        }
    }

    public void deleteRole(Long id) {
        AdminRole role = requireRole(id);
        if (role.getBuiltin() != null && role.getBuiltin() == 1) {
            throw new BizException("内置角色不能删除");
        }
        // 还有人在用的角色不能删，否则这些人会突然失去权限
        Long using = adminUserRoleMapper.selectCount(Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getRoleId, id));
        if (using > 0) {
            throw new BizException("还有 " + using + " 个管理员在使用这个角色，请先给他们换角色");
        }
        adminRoleMapper.deleteById(id);
        adminLogService.record("删除角色", role.getName());
    }

    // ---------------------------------------------------------------- 操作日志

    public PageVO<AdminLog> listLogs(String keyword, Integer page) {
        LambdaQueryWrapper<AdminLog> query = Wrappers.<AdminLog>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            query.and(w -> w.like(AdminLog::getAdminName, keyword).or().like(AdminLog::getAction, keyword)
                    .or().like(AdminLog::getDetail, keyword));
        }
        long total = adminLogMapper.selectCount(query);
        return new PageVO<>(total, adminLogMapper.selectList(query.orderByDesc(AdminLog::getId).last(limit(page))));
    }

    // ---------------------------------------------------------------- 内部方法

    private boolean isBuiltin(AdminUser admin) {
        return AdminDataInitializer.BUILTIN_USERNAME.equals(admin.getUsername());
    }

    private Set<Long> currentRoleIds(Long adminId) {
        return adminUserRoleMapper.selectList(Wrappers.<AdminUserRole>lambdaQuery().eq(AdminUserRole::getAdminId, adminId))
                .stream().map(AdminUserRole::getRoleId).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private AdminUser requireAdmin(Long id) {
        AdminUser admin = adminUserMapper.selectById(id);
        if (admin == null) {
            throw new BizException("管理员不存在");
        }
        return admin;
    }

    private AdminRole requireRole(Long id) {
        AdminRole role = adminRoleMapper.selectById(id);
        if (role == null) {
            throw new BizException("角色不存在");
        }
        return role;
    }

    /** 页码和条数都是服务端算出的整数，拼进 SQL 没有注入风险 */
    private String limit(Integer page) {
        int offset = (Math.max(page == null ? 1 : page, 1) - 1) * PAGE_SIZE;
        return "limit " + PAGE_SIZE + " offset " + offset;
    }
}

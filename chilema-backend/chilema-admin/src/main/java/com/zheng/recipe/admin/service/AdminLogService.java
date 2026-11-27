package com.zheng.recipe.admin.service;

import com.zheng.recipe.admin.config.AdminContext;
import com.zheng.recipe.entity.AdminLog;
import com.zheng.recipe.mapper.AdminLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * @className AdminLogService
 * @description 记录管理员做过的操作，出问题时可以查到是谁在什么时候做的
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminLogService {

    private static final int MAX_DETAIL_LENGTH = 500;

    private final AdminLogMapper adminLogMapper;

    /**
     * 以当前登录的管理员身份记录一次操作
     */
    public void record(String action, String detail) {
        AdminContext.Current current = AdminContext.get();
        record(current.getAdminId(), current.getUsername(), current.getIp(), action, detail);
    }

    /**
     * 登录时还没有登录态上下文，由调用方传入操作人
     */
    public void record(Long adminId, String adminName, String ip, String action, String detail) {
        AdminLog entry = new AdminLog();
        entry.setAdminId(adminId);
        entry.setAdminName(adminName);
        entry.setIp(ip);
        entry.setAction(action);
        entry.setDetail(detail != null && detail.length() > MAX_DETAIL_LENGTH ? detail.substring(0, MAX_DETAIL_LENGTH) : detail);
        entry.setCreateTime(LocalDateTime.now());
        try {
            adminLogMapper.insert(entry);
        } catch (Exception e) {
            // 日志写失败不应该让业务操作跟着失败，退而记到应用日志里
            log.error("写入操作日志失败, adminName={}, action={}, detail={}", adminName, action, detail, e);
        }
    }
}

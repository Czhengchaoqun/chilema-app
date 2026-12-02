package com.zheng.recipe.common;

/**
 * @className BizConstants
 * @description 小程序后端和管理后台都要用到的业务状态值
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
public final class BizConstants {

    private BizConstants() {
    }

    /** 菜谱公开审核状态：正常 */
    public static final int AUDIT_NORMAL = 0;
    /** 菜谱公开审核状态：待人工审核 */
    public static final int AUDIT_PENDING = 1;
    /** 菜谱公开审核状态：已被管理员下架 */
    public static final int AUDIT_TAKEN_DOWN = 2;

    /** 菜谱是否公开到广场 */
    public static final int PUBLIC_YES = 1;
    public static final int PUBLIC_NO = 0;

    /** 小程序用户状态：正常 / 被限制公开内容 */
    public static final int USER_NORMAL = 0;
    public static final int USER_BANNED = 1;

    /** 饭局类型：常用菜单 / 普通饭局 */
    public static final int MEAL_STANDING = 1;
    public static final int MEAL_NORMAL = 0;

    /** 举报状态：待处理 / 已处理 */
    public static final int REPORT_PENDING = 0;
    public static final int REPORT_HANDLED = 1;

    /** 意见反馈状态：待处理 / 已处理 */
    public static final int FEEDBACK_PENDING = 0;
    public static final int FEEDBACK_HANDLED = 1;

    /** 图片检测状态：检测中 / 通过 / 待人工复核 / 违规已删除 / 管理员删除 */
    public static final String IMAGE_PENDING = "PENDING";
    public static final String IMAGE_PASS = "PASS";
    public static final String IMAGE_REVIEW = "REVIEW";
    public static final String IMAGE_RISKY = "RISKY";
    public static final String IMAGE_DELETED = "DELETED";
}

package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className Recipe
 * @description 用户上传的一道菜谱
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_recipe")
public class Recipe {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String coverUrl;

    private String category;

    /** 食材清单，JSON 数组：[{name, amount}] */
    private String ingredients;

    /** 做法步骤，JSON 数组：[{text, imageUrl, images}]。images 是这一步的全部图片，imageUrl 是其中第一张 */
    private String steps;

    private String remark;

    /** 是否公开到广场：1-公开 0-仅自己可见 */
    private Integer publicFlag;

    /** 从别人的菜谱复制而来时，记录来源菜谱 ID */
    private Long sourceRecipeId;

    /** 来源菜谱作者的昵称（复制时的快照，原作者改名或删除菜谱后仍能展示出处） */
    private String sourceAuthor;

    /** 被别人复制到自己菜谱的次数 */
    private Integer forkCount;

    /** 公开审核状态：0-正常 1-待人工审核 2-已被管理员下架。只影响是否出现在广场，不影响作者自己查看 */
    private Integer auditStatus;

    /** 下架原因，展示给作者 */
    private String auditRemark;

    /** 被别人收藏的次数 */
    private Integer favoriteCount;

    /** 成品图，JSON 数组：["地址1", "地址2"]，最多 9 张。第一张同时存在 coverUrl 里作为封面 */
    private String images;

    /** 适合哪一餐。多个用逗号分隔，首尾也各带一个逗号，例如 ",早餐,晚餐,"，这样用 LIKE '%,早餐,%' 就能准确筛出来 */
    private String mealTypes;

    /** 从哪个平台导入的，例如"小红书"。自己录入的为空 */
    private String importSource;

    /** 导入或识别时的原文。整理成食材、步骤的过程可能有遗漏，留着原文供用户核对 */
    private String sourceText;

    /** 做菜视频的地址，一道菜最多一个。没有视频时为空 */
    private String videoUrl;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

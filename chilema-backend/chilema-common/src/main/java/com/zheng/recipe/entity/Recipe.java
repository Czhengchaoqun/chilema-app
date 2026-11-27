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

    /** 做法步骤，JSON 数组：[{text, imageUrl}] */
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

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

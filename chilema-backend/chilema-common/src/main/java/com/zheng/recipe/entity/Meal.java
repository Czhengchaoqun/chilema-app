package com.zheng.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @className Meal
 * @description 一次饭局（拼单），主人发起后分享给好友一起点菜
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@TableName("t_meal")
public class Meal {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ownerId;

    private String title;

    private String mealTime;

    private String remark;

    /** OPEN-点菜中 CLOSED-已结束 DISSOLVED-已被发起人解散（不能再点菜，也不能重新开放） */
    private String status;

    /** 分享码，好友凭它进入饭局，避免用自增 ID 被遍历 */
    private String shareCode;

    /** 主人还能收到几次"好友点菜"提醒。微信的订阅消息是用户同意一次才能发一条，所以要记次数 */
    private Integer notifyQuota;

    /** 是否为"常用菜单"：1-是 0-普通饭局。常用菜单每人最多一个，长期有效，菜单就是主人的全部菜谱，不能结束也不能解散 */
    private Integer standing;

    private LocalDateTime createTime;
}

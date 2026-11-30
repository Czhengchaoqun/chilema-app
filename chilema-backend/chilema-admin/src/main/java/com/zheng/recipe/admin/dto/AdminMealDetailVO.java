package com.zheng.recipe.admin.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @className AdminMealDetailVO
 * @description 管理后台查看一个饭局的点菜清单：饭局信息、每道菜被谁点了几份、每个参与人点了什么
 * @author zhengchaoqun
 * @date 2026/11/28 20:03
 */
@Data
public class AdminMealDetailVO {

    private Long id;

    private String title;

    /** 是否为常用菜单（长期有效、菜单是主人的全部菜谱），不是的话就是普通饭局 */
    private boolean standing;

    private String mealTime;

    private String remark;

    private String status;

    private Long ownerId;

    private String ownerName;

    private LocalDateTime createTime;

    /** 所有人已点的总份数 */
    private int totalCount;

    /** 菜单上的每道菜，被点得多的排在前面，没人点的排在最后 */
    private List<Dish> dishes;

    /** 参与人，按加入的先后排列 */
    private List<Member> members;

    /**
     * @className Dish
     * @description 菜单上的一道菜及其被点情况
     * @author zhengchaoqun
     * @date 2026/11/28 20:03
     */
    @Data
    public static class Dish {

        private Long recipeId;

        private String name;

        private String category;

        /** 所有人点的总份数，0 表示没人点 */
        private int totalQuantity;

        private List<Orderer> orderers;
    }

    /**
     * @className Orderer
     * @description 点了某道菜的人及份数
     * @author zhengchaoqun
     * @date 2026/11/28 20:03
     */
    @Data
    public static class Orderer {

        private Long userId;

        private String nickname;

        private int quantity;
    }

    /**
     * @className Member
     * @description 饭局参与人及其点的菜
     * @author zhengchaoqun
     * @date 2026/11/28 20:03
     */
    @Data
    public static class Member {

        private Long userId;

        private String nickname;

        /** 是否为发起人 */
        private boolean owner;

        /** 口味备注，例如"不吃辣" */
        private String remark;

        private LocalDateTime joinTime;

        /** 这个人点的总份数 */
        private int itemCount;

        private List<MemberDish> dishes;
    }

    /**
     * @className MemberDish
     * @description 某个参与人点的一道菜
     * @author zhengchaoqun
     * @date 2026/11/28 20:03
     */
    @Data
    public static class MemberDish {

        private String name;

        private int quantity;
    }
}

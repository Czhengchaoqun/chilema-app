package com.zheng.recipe.dto;

import lombok.Data;

import java.util.List;

/**
 * @className MealDetailVO
 * @description 饭局点菜页出参：菜单、每道菜被谁点了多少、参与人列表，小程序轮询它实现多人实时同步
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class MealDetailVO {

    private Long id;

    private String title;

    private String mealTime;

    private String remark;

    private String status;

    private String shareCode;

    /** 是否为常用菜单：长期有效，菜单是主人的全部菜谱 */
    private boolean standing;

    private String ownerName;

    private String ownerAvatar;

    /** 当前用户是否为发起人 */
    private boolean owner;

    /** 当前用户自己的口味备注 */
    private String myRemark;

    /** 所有人已点的总份数 */
    private int totalCount;

    /** 主人是否还有可用的"好友点菜"提醒次数，只对发起人有意义 */
    private boolean notifyOn;

    private List<Dish> menu;

    private List<Member> members;

    /**
     * @className Dish
     * @description 菜单上的一道菜及其被点情况
     * @author zhengchaoqun
     * @date 2026/11/27 14:11
     */
    @Data
    public static class Dish {

        private Long recipeId;

        private String name;

        private String coverUrl;

        private String category;

        /** 所有食材的名称，用空格连在一起。小程序用它对照大家的忌口备注，提示哪道菜可能不合适 */
        private String ingredientNames;

        /** 当前用户点的份数 */
        private int myQuantity;

        /** 所有人点的总份数 */
        private int totalQuantity;

        private List<Orderer> orderedBy;
    }

    /**
     * @className Orderer
     * @description 点了某道菜的人及份数
     * @author zhengchaoqun
     * @date 2026/11/27 14:11
     */
    @Data
    public static class Orderer {

        private Long userId;

        private String nickname;

        private String avatarUrl;

        private int quantity;
    }

    /**
     * @className Member
     * @description 饭局参与人及其点菜汇总
     * @author zhengchaoqun
     * @date 2026/11/27 14:11
     */
    @Data
    public static class Member {

        private Long userId;

        private String nickname;

        private String avatarUrl;

        private String remark;

        /** 是否为发起人 */
        private boolean owner;

        /** 该参与人点的总份数 */
        private int itemCount;

        /** 该参与人点的菜，用于"按人查看" */
        private List<MemberDish> dishes;
    }

    /**
     * @className MemberDish
     * @description 某个参与人点的一道菜
     * @author zhengchaoqun
     * @date 2026/11/27 14:11
     */
    @Data
    public static class MemberDish {

        private String name;

        private int quantity;
    }
}

package com.zheng.recipe.dto;

import lombok.Data;

import java.util.List;

/**
 * @className ShoppingItemVO
 * @description 买菜清单里的一样食材：把饭局里被点的菜用到的同名食材合并在一起
 * @author zhengchaoqun
 * @date 2026/11/27 16:58
 */
@Data
public class ShoppingItemVO {

    /** 食材名 */
    private String name;

    /** 合计用量，例如"6 个"；用量写法不统一、没法相加时为空，看 details */
    private String total;

    /** 这样食材分别用在哪些菜里，例如"番茄炒蛋 ×2：2 个" */
    private List<String> details;
}

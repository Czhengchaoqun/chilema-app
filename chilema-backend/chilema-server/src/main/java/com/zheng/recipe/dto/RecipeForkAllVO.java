package com.zheng.recipe.dto;

import lombok.Data;

/**
 * @className RecipeForkAllVO
 * @description 一键收录某位作者全部公开菜谱的结果
 * @author zhengchaoqun
 * @date 2026/11/30 15:21
 */
@Data
public class RecipeForkAllVO {

    /** 这次新收录的数量 */
    private int copiedCount;

    /** 之前已经收录过、这次跳过的数量 */
    private int existedCount;

    /** 作者公开的菜谱超过单次上限时，还剩多少道没收录，再点一次可以继续 */
    private int remainingCount;
}

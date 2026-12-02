package com.zheng.recipe.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * @className RecipeBatchResultVO
 * @description 批量操作的结果，小程序据此提示成功、待审核和失败各有多少
 * @author zhengchaoqun
 * @date 2026/11/27 16:50
 */
@Data
public class RecipeBatchResultVO {

    /** 操作成功的数量（批量公开时指直接进入广场的数量） */
    private int successCount;

    /** 批量公开时，需要等管理员审核通过才进广场的数量 */
    private int pendingCount;

    /** 没有操作成功的菜名，例如内容未通过检测 */
    private List<String> failedNames = new ArrayList<>();

    /** 批量公开时，因为成品图或步骤图是从其他平台导入的而没有公开的菜名 */
    private List<String> importedNames = new ArrayList<>();
}

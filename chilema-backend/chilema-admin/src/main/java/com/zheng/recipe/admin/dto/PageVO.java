package com.zheng.recipe.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * @className PageVO
 * @description 管理后台分页查询的统一出参
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Data
@AllArgsConstructor
public class PageVO<T> {

    private long total;

    private List<T> list;
}

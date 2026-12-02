package com.zheng.recipe.dto;

import lombok.Data;

import java.util.List;

/**
 * @className StepDTO
 * @description 菜谱中的一个做法步骤
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class StepDTO {

    private String text;

    /** 这一步的第一张图。早期一步只能配一张图时用的字段，保留下来给旧版小程序用，内容始终等于 images 的第一张 */
    private String imageUrl;

    /** 这一步的全部图片，按顺序 */
    private List<String> images;
}

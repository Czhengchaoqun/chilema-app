package com.zheng.recipe.dto;

import lombok.Data;

import javax.validation.constraints.Size;

/**
 * @className MemberRemarkRequest
 * @description 参与人填写口味备注入参
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
public class MemberRemarkRequest {

    @Size(max = 100, message = "备注最多 100 个字")
    private String remark;
}

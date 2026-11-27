package com.zheng.recipe.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @className AdminProperties
 * @description 管理后台的业务配置
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AdminProperties {

    private Upload upload = new Upload();

    @Data
    public static class Upload {
        /** 小程序后端保存图片的目录 */
        private String dir;
    }
}

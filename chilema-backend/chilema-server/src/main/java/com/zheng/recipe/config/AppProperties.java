package com.zheng.recipe.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @className AppProperties
 * @description 承载微信登录、图片存储、AI 识别三块业务配置
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Wx wx = new Wx();

    private Upload upload = new Upload();

    private Ai ai = new Ai();

    private Llm llm = new Llm();

    @Data
    public static class Wx {
        private String appId;
        private String appSecret;
        /** 为 true 时跳过微信接口，直接用请求中的 mockUser 作为身份 */
        private boolean mockLogin;
        /** 微信消息推送 Token，用于校验回调签名 */
        private String callbackToken;
        /** "好友点菜提醒"订阅消息的配置 */
        private Subscribe subscribe = new Subscribe();
    }

    @Data
    public static class Subscribe {
        /** 订阅消息模板 ID，为空则不发提醒 */
        private String templateId;
        /** 模板里三个字段的键名，要和在微信后台选的模板对应；留空的字段不发送 */
        private String titleKey;
        private String userKey;
        private String timeKey;
    }

    @Data
    public static class Upload {
        /** 图片本地存储目录 */
        private String dir;
        /** 图片对外访问前缀 */
        private String baseUrl;
    }

    @Data
    public static class Ai {
        private String apiKey;
        private String baseUrl;
        private String model;
    }

    /** 国内大模型（OpenAI 兼容接口），用于识别菜谱文字和图片。配置了它就优先用它 */
    @Data
    public static class Llm {
        private String apiKey;
        private String baseUrl;
        /** 整理文字用的模型 */
        private String textModel;
        /** 看图用的模型 */
        private String visionModel;
    }
}

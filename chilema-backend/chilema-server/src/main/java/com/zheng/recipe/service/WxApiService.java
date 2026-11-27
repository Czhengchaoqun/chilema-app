package com.zheng.recipe.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * @className WxApiService
 * @description 调用微信服务端接口的公共入口，负责 access_token 的获取、缓存和失效重试
 * @author zhengchaoqun
 * @date 2026/11/27 16:58
 */
@Service
@RequiredArgsConstructor
public class WxApiService {

    private static final String TOKEN_URL = "https://api.weixin.qq.com/cgi-bin/stable_token";
    /** access_token 失效相关的错误码，遇到后强制刷新 token 重试一次 */
    private static final int ERR_TOKEN_INVALID = 40001;
    private static final int ERR_TOKEN_EXPIRED = 42001;

    private final AppProperties appProperties;

    private final ObjectMapper objectMapper;

    private final RestTemplate restTemplate = new RestTemplate();

    private volatile String accessToken;

    private volatile long accessTokenExpireAt;

    /**
     * 是否能调用微信服务端接口。mock 登录下没有真实 openid，或没配 AppSecret 时都调不了
     */
    public boolean enabled() {
        AppProperties.Wx wx = appProperties.getWx();
        return !wx.isMockLogin() && StringUtils.hasText(wx.getAppId()) && StringUtils.hasText(wx.getAppSecret());
    }

    /**
     * 带 access_token 调用微信接口。
     *
     * @param urlPrefix 以"access_token="结尾的接口地址，token 由本方法拼上
     */
    public JsonNode postWithToken(String urlPrefix, Map<String, Object> body) throws IOException {
        // 1. 正常调用
        JsonNode json = postJson(urlPrefix + getAccessToken(false), body);
        // 2. token 被微信判定失效时，强制刷新后重试一次
        int errcode = json.path("errcode").asInt(0);
        if (errcode == ERR_TOKEN_INVALID || errcode == ERR_TOKEN_EXPIRED) {
            json = postJson(urlPrefix + getAccessToken(true), body);
        }
        return json;
    }

    private synchronized String getAccessToken(boolean forceRefresh) throws IOException {
        // 1. 缓存未过期直接用
        if (!forceRefresh && accessToken != null && System.currentTimeMillis() < accessTokenExpireAt) {
            return accessToken;
        }
        // 2. 使用 stable_token 接口：重复获取不会让之前的 token 失效，多实例部署时互不影响
        Map<String, Object> body = new HashMap<>();
        body.put("grant_type", "client_credential");
        body.put("appid", appProperties.getWx().getAppId());
        body.put("secret", appProperties.getWx().getAppSecret());
        body.put("force_refresh", forceRefresh);
        JsonNode json = postJson(TOKEN_URL, body);
        if (!json.hasNonNull("access_token")) {
            throw new IOException("获取微信 access_token 失败: " + json);
        }
        accessToken = json.get("access_token").asText();
        // 3. 提前 5 分钟视为过期，避免用到临界的 token
        accessTokenExpireAt = System.currentTimeMillis() + (json.path("expires_in").asLong(7200) - 300) * 1000;
        return accessToken;
    }

    private JsonNode postJson(String url, Map<String, Object> body) throws IOException {
        // 请求体按 UTF-8 字节发送：RestTemplate 发字符串默认用 ISO-8859-1，中文会乱码
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        byte[] payload = objectMapper.writeValueAsBytes(body);
        // 微信返回的 Content-Type 不固定，按字节接收后自己解析
        byte[] response = restTemplate.postForObject(url, new HttpEntity<>(payload, headers), byte[].class);
        return objectMapper.readTree(response == null ? new byte[0] : response);
    }
}

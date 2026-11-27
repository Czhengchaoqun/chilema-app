package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.UploadFiles;
import com.zheng.recipe.config.AppProperties;
import com.zheng.recipe.entity.ImageCheck;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.ImageCheckMapper;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static com.zheng.recipe.common.BizConstants.IMAGE_PASS;
import static com.zheng.recipe.common.BizConstants.IMAGE_PENDING;
import static com.zheng.recipe.common.BizConstants.IMAGE_REVIEW;
import static com.zheng.recipe.common.BizConstants.IMAGE_RISKY;

/**
 * @className ContentSecurityService
 * @description 调用微信内容安全接口检测用户提交的文字和图片，并处理图片检测的异步回调
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContentSecurityService {

    private static final String MSG_CHECK_URL = "https://api.weixin.qq.com/wxa/msg_sec_check?access_token=";
    private static final String MEDIA_CHECK_URL = "https://api.weixin.qq.com/wxa/media_check_async?access_token=";

    /** 微信文本检测单次内容有长度上限，超长文本分段检测 */
    private static final int TEXT_CHUNK_SIZE = 2000;
    /** 检测场景：1-资料 2-评论 3-论坛 4-社交日志。菜谱属于用户发布的内容，按论坛场景检测 */
    private static final int SCENE_FORUM = 3;
    private static final int MEDIA_TYPE_IMAGE = 2;
    private static final int API_VERSION = 2;
    private static final String SUGGEST_PASS = "pass";
    private static final String SUGGEST_RISKY = "risky";

    /**
     * @className TextResult
     * @description 文本检测结论：通过、需人工复核、违规
     * @author zhengchaoqun
     * @date 2026/11/27 15:56
     */
    public enum TextResult {
        PASS, REVIEW, RISKY
    }

    private final AppProperties appProperties;

    private final UserMapper userMapper;

    private final ImageCheckMapper imageCheckMapper;

    private final ObjectMapper objectMapper;

    private final WxApiService wxApiService;

    /**
     * 是否启用检测。mock 登录下没有真实 openid，或没配 AppSecret 时无法调用微信接口，直接跳过
     */
    public boolean enabled() {
        return wxApiService.enabled();
    }

    public TextResult checkText(Long userId, String text) {
        // 1. 未启用或没有内容时直接放行
        if (!enabled() || !StringUtils.hasText(text)) {
            return TextResult.PASS;
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            return TextResult.REVIEW;
        }

        // 2. 分段检测，取最严重的结论；任何一段判定违规就不用再查后面的
        TextResult worst = TextResult.PASS;
        for (int start = 0; start < text.length(); start += TEXT_CHUNK_SIZE) {
            String chunk = text.substring(start, Math.min(text.length(), start + TEXT_CHUNK_SIZE));
            Map<String, Object> body = new HashMap<>();
            body.put("content", chunk);
            body.put("version", API_VERSION);
            body.put("scene", SCENE_FORUM);
            body.put("openid", user.getOpenid());
            TextResult result;
            try {
                JsonNode json = wxApiService.postWithToken(MSG_CHECK_URL, body);
                String suggest = json.path("result").path("suggest").asText("");
                if (json.path("errcode").asInt(0) != 0) {
                    // 2.1 接口报错（例如用户近两小时未访问小程序）：无法给出结论，交给人工复核，不直接拦截用户
                    log.warn("微信文本检测返回错误, userId={}, response={}", userId, json);
                    result = TextResult.REVIEW;
                } else if (SUGGEST_PASS.equals(suggest)) {
                    result = TextResult.PASS;
                } else if (SUGGEST_RISKY.equals(suggest)) {
                    result = TextResult.RISKY;
                } else {
                    result = TextResult.REVIEW;
                }
            } catch (Exception e) {
                // 2.2 网络等异常同样按"需人工复核"处理，避免微信接口抖动导致用户无法保存
                log.error("调用微信文本检测异常, userId={}", userId, e);
                result = TextResult.REVIEW;
            }
            if (result == TextResult.RISKY) {
                return TextResult.RISKY;
            }
            if (result == TextResult.REVIEW) {
                worst = TextResult.REVIEW;
            }
        }
        return worst;
    }

    /**
     * 用于昵称、饭局名称、备注等不进人工审核流程的短文本：只有明确违规才拦截
     */
    public void assertTextSafe(Long userId, String text) {
        if (checkText(userId, text) == TextResult.RISKY) {
            throw new BizException("内容含有不适合发布的信息，请修改后再试");
        }
    }

    /**
     * 图片上传成功后提交微信异步检测。结果要几分钟到半小时后才通过回调返回，期间图片可正常使用
     */
    public void submitImageCheck(Long userId, String url, String relativePath) {
        if (!enabled()) {
            return;
        }
        // 1. 先落一条检测记录，回调时凭 trace_id 找回
        LocalDateTime now = LocalDateTime.now();
        ImageCheck check = new ImageCheck();
        check.setUserId(userId);
        check.setUrl(url);
        check.setRelativePath(relativePath);
        check.setStatus(IMAGE_PENDING);
        check.setCreateTime(now);
        check.setUpdateTime(now);
        imageCheckMapper.insert(check);

        // 2. 提交检测。微信会自己来下载图片，所以 url 必须是公网可访问的地址
        try {
            User user = userMapper.selectById(userId);
            Map<String, Object> body = new HashMap<>();
            body.put("media_url", url);
            body.put("media_type", MEDIA_TYPE_IMAGE);
            body.put("version", API_VERSION);
            body.put("scene", SCENE_FORUM);
            body.put("openid", user.getOpenid());
            JsonNode json = wxApiService.postWithToken(MEDIA_CHECK_URL, body);
            if (json.path("errcode").asInt(0) == 0 && json.hasNonNull("trace_id")) {
                check.setTraceId(json.get("trace_id").asText());
            } else {
                // 2.1 提交失败的图片转人工复核，保证每张图都有人或机器看过
                log.warn("提交微信图片检测失败, url={}, response={}", url, json);
                check.setStatus(IMAGE_REVIEW);
            }
        } catch (Exception e) {
            log.error("提交微信图片检测异常, url={}", url, e);
            check.setStatus(IMAGE_REVIEW);
        }
        check.setUpdateTime(LocalDateTime.now());
        imageCheckMapper.updateById(check);
    }

    /**
     * 校验回调确实来自微信：把 token、timestamp、nonce 按字典序排序后拼接做 SHA1，与 signature 比较
     */
    public boolean verifySignature(String signature, String timestamp, String nonce) {
        String token = appProperties.getWx().getCallbackToken();
        if (!StringUtils.hasText(token) || signature == null || timestamp == null || nonce == null) {
            return false;
        }
        String[] parts = {token, timestamp, nonce};
        Arrays.sort(parts);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1")
                    .digest((parts[0] + parts[1] + parts[2]).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            // 用固定耗时的比较，避免通过响应时间猜出签名
            return MessageDigest.isEqual(hex.toString().getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            return false;
        }
    }

    /**
     * 处理微信推送的图片检测结果（事件 wxa_media_check）
     */
    public void handleMediaCheckCallback(String body) {
        // 1. 只处理图片检测事件，其他消息忽略
        JsonNode json;
        try {
            json = objectMapper.readTree(body);
        } catch (IOException e) {
            log.warn("微信回调内容不是 JSON，请确认消息推送的数据格式选择了 JSON, body={}", body);
            return;
        }
        if (!"wxa_media_check".equals(json.path("Event").asText())) {
            return;
        }
        String traceId = json.path("trace_id").asText("");
        ImageCheck check = !StringUtils.hasText(traceId) ? null
                : imageCheckMapper.selectOne(Wrappers.<ImageCheck>lambdaQuery().eq(ImageCheck::getTraceId, traceId));
        // 2. 只更新仍在检测中的记录，防止微信重复推送覆盖管理员已经处理过的结果
        if (check == null || !IMAGE_PENDING.equals(check.getStatus())) {
            return;
        }

        // 3. 按结论处理：通过-放行；违规-直接删除文件；疑似-留给管理员在后台复核
        String suggest = json.path("result").path("suggest").asText("");
        check.setLabel(json.path("result").path("label").asInt(0));
        if (SUGGEST_PASS.equals(suggest)) {
            check.setStatus(IMAGE_PASS);
        } else if (SUGGEST_RISKY.equals(suggest)) {
            UploadFiles.delete(appProperties.getUpload().getDir(), check.getRelativePath());
            check.setStatus(IMAGE_RISKY);
            log.warn("图片被判定违规并已删除, checkId={}, userId={}, url={}", check.getId(), check.getUserId(), check.getUrl());
        } else {
            check.setStatus(IMAGE_REVIEW);
        }
        check.setUpdateTime(LocalDateTime.now());
        imageCheckMapper.updateById(check);
    }
}

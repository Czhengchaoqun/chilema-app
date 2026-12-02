package com.zheng.recipe.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.config.AppProperties;
import com.zheng.recipe.dto.IngredientDTO;
import com.zheng.recipe.dto.RecipeDraft;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * @className LlmRecipeClient
 * @description 调用国内大模型（通义千问等提供 OpenAI 兼容接口的服务）把一段文字或几张图片整理成菜谱草稿
 * @author zhengchaoqun
 * @date 2026/11/30 15:57
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmRecipeClient {

    /** 大模型返回的内容不受我们控制，这里把各字段限制在录入页和保存接口允许的长度内，避免识别出来却保存不了 */
    private static final int MAX_NAME = 30;
    private static final int MAX_ITEM = 20;
    private static final int MAX_STEP = 300;
    private static final int MAX_REMARK = 500;
    private static final int MAX_ROWS = 50;

    private static final int CONNECT_TIMEOUT_MILLIS = 10000;

    /** 让模型看视频时每秒看几帧 */
    private static final double VIDEO_FPS = 0.5;

    /** 格式说明里步骤那一段的占位，发请求时换成上面两种写法之一 */
    private static final String STEPS_MARK = "<steps>";

    /** 告诉模型按什么格式回答。不依赖各家不完全一致的"JSON 模式"，直接在指令里写清楚 */
    private static final String FORMAT_PROMPT = "\n只输出一个 JSON 对象，不要输出任何其他文字，也不要用代码块包起来。格式：\n"
            + "{\"name\":\"菜名\",\"category\":\"荤菜、素菜、汤羹、主食、凉菜、甜品、饮品、其他 之一\","
            + "\"ingredients\":[{\"name\":\"食材\",\"amount\":\"用量，没写就留空\"}],"
            + "\"steps\":" + STEPS_MARK + ",\"remark\":\"小贴士，没有就留空；有多条时每条单独一行，前面加上 1. 2. 3. 这样的序号\"}\n"
            + "菜名只写这道菜本身的名字，去掉\"超下饭\"\"一口沦陷\"这类宣传语，不超过 15 个字。";

    /** 普通情况下步骤是一串文字；图片里的照片标了编号时，每一步的文字和它配的照片编号成对输出，这样两者不会错位 */
    private static final String STEPS_PLAIN = "[\"第一步的做法\",\"第二步的做法\"]";
    private static final String STEPS_WITH_PHOTO = "[{\"text\":\"这一步的文字，只有照片没有文字时留空\",\"photo\":这一步配的照片的编号，没有照片填 0}],"
            + "\"coverPhoto\":最能代表这道菜成品的那张照片的编号，没有填 0";

    private final AppProperties appProperties;

    private final ObjectMapper objectMapper;

    /** 是否配置了国内大模型 */
    public boolean available() {
        return StringUtils.hasText(appProperties.getLlm().getApiKey());
    }

    /**
     * @param systemPrompt 对模型的总体要求
     * @param userText     这一次要整理的内容或说明
     * @param images       图片，每张是一个 data:image/...;base64,... 形式的字符串；只识别文字时传空列表
     * @param videoUrl     要模型看的视频的地址，模型那边会自己去下载，所以必须是公网能直接打开的；没有视频传 null。
     *                     模型只看画面和画面上的字幕，听不到声音
     * @param withPhotos   是否让模型同时说明成品图和每一步配的是哪张照片。照片的编号要么已经标在图片上，要么由 numberImages 给出
     * @param numberImages 是否在每张图片前面加一行"第 N 张图"。让模型按"第几张"来指明图片时用
     * @param readTimeoutMillis 最多等模型多久。调用方后面还有别的事要做时传短一些，免得整个请求超时
     * @return 整理出的草稿；内容不是菜谱时菜名为空串。调用失败时抛出 BizException
     */
    public RecipeDraft recognize(String systemPrompt, String userText, List<String> images, String videoUrl, boolean withPhotos, boolean numberImages, int readTimeoutMillis) {
        AppProperties.Llm llm = appProperties.getLlm();

        // 1. 组装请求。带图片或视频时用看图模型，图片以内嵌的方式、视频以地址的方式放在文字说明前面。
        //    需要模型按"第几张"指明图片时，每张图前面先写明它是第几张，不让模型自己数
        ObjectNode body = objectMapper.createObjectNode();
        boolean hasVideo = StringUtils.hasText(videoUrl);
        body.put("model", images.isEmpty() && !hasVideo ? llm.getTextModel() : llm.getVisionModel());
        body.put("temperature", 0.1);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt + FORMAT_PROMPT.replace(STEPS_MARK, withPhotos ? STEPS_WITH_PHOTO : STEPS_PLAIN));
        ObjectNode user = messages.addObject().put("role", "user");
        if (images.isEmpty() && !hasVideo) {
            user.put("content", userText);
        } else {
            ArrayNode content = user.putArray("content");
            if (hasVideo) {
                // fps 是每秒看几帧。做菜视频节奏慢，两秒看一帧足够看清每一步和字幕，看得越密越慢、越贵
                ObjectNode video = content.addObject().put("type", "video_url").put("fps", VIDEO_FPS);
                video.putObject("video_url").put("url", videoUrl);
            }
            for (int i = 0; i < images.size(); i++) {
                if (numberImages) {
                    content.addObject().put("type", "text").put("text", "第 " + (i + 1) + " 张图：");
                }
                content.addObject().put("type", "image_url").putObject("image_url").put("url", images.get(i));
            }
            content.addObject().put("type", "text").put("text", userText);
        }

        // 2. 调用接口
        String answer;
        try {
            String baseUrl = llm.getBaseUrl().endsWith("/") ? llm.getBaseUrl().substring(0, llm.getBaseUrl().length() - 1) : llm.getBaseUrl();
            HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + "/chat/completions").openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(readTimeoutMillis);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + llm.getApiKey());
            try (OutputStream out = connection.getOutputStream()) {
                out.write(objectMapper.writeValueAsBytes(body));
            }
            int status = connection.getResponseCode();
            String response;
            try (InputStream in = status < 400 ? connection.getInputStream() : connection.getErrorStream()) {
                response = in == null ? "" : readAll(in);
            }
            if (status != 200) {
                // 只记录状态码和对方的报错，不记录请求内容（里面有密钥和用户的图片）
                log.error("调用大模型失败, status={}, response={}", status, response.length() > 500 ? response.substring(0, 500) : response);
                throw new BizException("识别失败，请稍后重试或手动录入");
            }
            answer = objectMapper.readTree(response).path("choices").path(0).path("message").path("content").asText("");
        } catch (IOException e) {
            log.error("调用大模型失败", e);
            throw new BizException("识别失败，请稍后重试或手动录入");
        }

        // 3. 解析回答。有的模型还是会在 JSON 前后加说明或代码块标记，所以只取第一个 { 到最后一个 } 之间的部分
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end <= start) {
            log.warn("大模型的回答里没有 JSON, answer={}", answer.length() > 200 ? answer.substring(0, 200) : answer);
            throw new BizException("识别失败，请稍后重试或手动录入");
        }
        JsonNode json;
        RecipeDraft draft;
        try {
            json = objectMapper.readTree(answer.substring(start, end + 1));
            // 步骤是"文字 + 照片编号"成对给的时候，拆成草稿里的两个列表：steps 放文字，stepPhotos 放编号
            if (json.isObject() && json.path("steps").isArray() && json.path("steps").path(0).isObject()) {
                ArrayNode texts = objectMapper.createArrayNode();
                ArrayNode stepPhotoNumbers = objectMapper.createArrayNode();
                for (JsonNode step : json.path("steps")) {
                    texts.add(step.path("text").asText(""));
                    stepPhotoNumbers.add(step.path("photo").asInt(0));
                }
                ((ObjectNode) json).set("steps", texts);
                ((ObjectNode) json).set("stepPhotos", stepPhotoNumbers);
            }
            draft = objectMapper.readerFor(RecipeDraft.class)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(json);
        } catch (IOException e) {
            log.warn("大模型的回答不是约定的格式", e);
            throw new BizException("识别失败，请稍后重试或手动录入");
        }

        // 4. 整理：去掉存不了的表情符号，各字段限制长度，丢弃空行
        draft.setName(limit(draft.getName(), MAX_NAME));
        draft.setCategory(limit(draft.getCategory(), 10));
        draft.setRemark(limit(draft.getRemark(), MAX_REMARK));
        List<IngredientDTO> ingredients = new ArrayList<>();
        if (draft.getIngredients() != null) {
            for (IngredientDTO ingredient : draft.getIngredients()) {
                if (ingredient != null && StringUtils.hasText(ingredient.getName()) && ingredients.size() < MAX_ROWS) {
                    ingredient.setName(limit(ingredient.getName(), MAX_ITEM));
                    ingredient.setAmount(limit(ingredient.getAmount(), MAX_ITEM));
                    ingredients.add(ingredient);
                }
            }
        }
        draft.setIngredients(ingredients);
        List<String> steps = new ArrayList<>();
        // 步骤对应的照片编号要和步骤一起筛，丢掉空步骤时把它的编号也丢掉，否则后面的会错位
        List<Integer> stepPhotos = new ArrayList<>();
        if (draft.getSteps() != null) {
            for (int i = 0; i < draft.getSteps().size(); i++) {
                String step = draft.getSteps().get(i);
                Integer photo = draft.getStepPhotos() != null && i < draft.getStepPhotos().size() ? draft.getStepPhotos().get(i) : null;
                // 没有文字但配了照片的步骤要留着：有的菜谱某一步只有一张图
                if ((StringUtils.hasText(step) || (photo != null && photo > 0)) && steps.size() < MAX_ROWS) {
                    steps.add(limit(step, MAX_STEP));
                    stepPhotos.add(photo == null ? 0 : photo);
                }
            }
        }
        draft.setSteps(steps);
        draft.setStepPhotos(stepPhotos);
        return draft;
    }

    private String limit(String text, int max) {
        // 表情符号是 4 字节字符，有的库表存不了，统一去掉
        String clean = (text == null ? "" : text).replaceAll("[\\x{10000}-\\x{10FFFF}]", "").trim();
        return clean.length() <= max ? clean : clean.substring(0, max);
    }

    private String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}

package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.zheng.recipe.config.AppProperties;
import com.zheng.recipe.entity.Meal;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.MealMapper;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * @className MealNotifyService
 * @description 好友在饭局里点菜时，通过微信订阅消息提醒主人
 * @author zhengchaoqun
 * @date 2026/11/27 16:58
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MealNotifyService {

    private static final String SEND_URL = "https://api.weixin.qq.com/cgi-bin/message/subscribe/send?access_token=";
    /** 主人最多累积的提醒次数，避免无限累加 */
    private static final int MAX_QUOTA = 5;
    /** 订阅消息里 thing 类型的字段最多 20 个字，超出会被微信拒收 */
    private static final int THING_MAX_LENGTH = 20;

    private final AppProperties appProperties;

    private final MealMapper mealMapper;

    private final UserMapper userMapper;

    private final WxApiService wxApiService;

    /**
     * 主人在小程序里同意了一次订阅消息后调用，提醒次数 +1
     */
    public void addQuota(Long mealId) {
        mealMapper.update(null, Wrappers.<Meal>lambdaUpdate()
                .eq(Meal::getId, mealId)
                .lt(Meal::getNotifyQuota, MAX_QUOTA)
                .setSql("notify_quota = notify_quota + 1"));
    }

    /**
     * 有好友在饭局里点了菜，提醒主人。没有可用次数、没配模板或微信接口不可用时什么都不做
     */
    public void notifyOwner(Meal meal, User orderUser) {
        // 1. 没配模板或调不了微信接口，直接返回
        AppProperties.Subscribe config = appProperties.getWx().getSubscribe();
        if (!StringUtils.hasText(config.getTemplateId()) || !wxApiService.enabled()) {
            return;
        }

        // 2. 先在数据库里把次数减一，减成功了才发。这样多个好友同时点菜也不会超发
        int consumed = mealMapper.update(null, Wrappers.<Meal>lambdaUpdate()
                .eq(Meal::getId, meal.getId())
                .gt(Meal::getNotifyQuota, 0)
                .setSql("notify_quota = notify_quota - 1"));
        if (consumed == 0) {
            return;
        }

        // 3. 组装消息。字段键名由配置决定，要和微信后台选用的模板对应
        User owner = userMapper.selectById(meal.getOwnerId());
        if (owner == null) {
            return;
        }
        Map<String, Object> data = new HashMap<>();
        putField(data, config.getTitleKey(), limit(meal.getTitle()));
        putField(data, config.getUserKey(), limit(orderUser.getNickname() + " 点菜了"));
        putField(data, config.getTimeKey(), LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        Map<String, Object> body = new HashMap<>();
        body.put("touser", owner.getOpenid());
        body.put("template_id", config.getTemplateId());
        body.put("page", "pages/meal-order/index?code=" + meal.getShareCode());
        body.put("data", data);

        // 4. 异步发送：好友点菜的请求不必等微信接口返回，发送失败也不影响点菜
        CompletableFuture.runAsync(() -> {
            try {
                JsonNode json = wxApiService.postWithToken(SEND_URL, body);
                if (json.path("errcode").asInt(0) != 0) {
                    log.warn("发送点菜提醒失败, mealId={}, response={}", meal.getId(), json);
                }
            } catch (Exception e) {
                log.error("发送点菜提醒异常, mealId={}", meal.getId(), e);
            }
        });
    }

    private void putField(Map<String, Object> data, String key, String value) {
        if (StringUtils.hasText(key)) {
            data.put(key, Collections.singletonMap("value", value));
        }
    }

    private String limit(String text) {
        return text.length() > THING_MAX_LENGTH ? text.substring(0, THING_MAX_LENGTH) : text;
    }
}

package com.zheng.recipe.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.Result;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.config.AppProperties;
import com.zheng.recipe.dto.LoginRequest;
import com.zheng.recipe.dto.LoginVO;
import com.zheng.recipe.dto.UserUpdateRequest;
import com.zheng.recipe.dto.UserVO;
import com.zheng.recipe.entity.User;
import com.zheng.recipe.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * @className UserService
 * @description 微信登录换取身份、维护用户昵称头像
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private static final String WX_SESSION_URL =
            "https://api.weixin.qq.com/sns/jscode2session?appid={appid}&secret={secret}&js_code={code}&grant_type=authorization_code";

    private final UserMapper userMapper;

    private final AppProperties appProperties;

    private final ObjectMapper objectMapper;

    private final ContentSecurityService contentSecurityService;

    private final RestTemplate restTemplate = new RestTemplate();

    public LoginVO login(LoginRequest request) {
        // 1. 确定 openid
        String openid;
        AppProperties.Wx wx = appProperties.getWx();
        if (wx.isMockLogin()) {
            // 1.1 mock 模式：不调微信，用 mockUser 区分身份，便于本地模拟"主人"和多个"好友"
            openid = "mock_" + (StringUtils.hasText(request.getMockUser()) ? request.getMockUser().trim() : "host");
        } else {
            // 1.2 正式模式：用 wx.login 的 code 向微信换取 openid
            if (!StringUtils.hasText(request.getCode())) {
                throw new BizException("登录凭证为空");
            }
            if (!StringUtils.hasText(wx.getAppId()) || !StringUtils.hasText(wx.getAppSecret())) {
                throw new BizException("服务端未配置小程序 AppID / AppSecret");
            }
            try {
                // 微信该接口返回的 Content-Type 是 text/plain，按字符串接收后再解析
                String body = restTemplate.getForObject(WX_SESSION_URL, String.class,
                        wx.getAppId(), wx.getAppSecret(), request.getCode());
                JsonNode json = objectMapper.readTree(body);
                if (!json.hasNonNull("openid")) {
                    log.warn("微信登录失败, response={}", body);
                    throw new BizException("微信登录失败，请重试");
                }
                openid = json.get("openid").asText();
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                log.error("调用微信 jscode2session 异常", e);
                throw new BizException("微信登录失败，请重试");
            }
        }

        // 2. 查用户，首次登录自动注册
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getOpenid, openid));
        if (user == null) {
            user = new User();
            user.setOpenid(openid);
            // 微信已不再下发真实昵称，先给一个默认昵称，用户可在"我的"里修改
            user.setNickname("食客" + ThreadLocalRandom.current().nextInt(1000, 10000));
            user.setToken(UUID.randomUUID().toString().replace("-", ""));
            user.setStatus(0);
            user.setCreateTime(LocalDateTime.now());
            try {
                userMapper.insert(user);
            } catch (DuplicateKeyException e) {
                // 小程序启动时可能并发发起两次登录，openid 唯一索引冲突说明另一个请求已注册成功，直接取用
                user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getOpenid, openid));
            }
        }

        // 3. 返回 token 和用户信息
        LoginVO vo = new LoginVO();
        vo.setToken(user.getToken());
        vo.setUser(toVO(user));
        return vo;
    }

    public UserVO currentUser() {
        return toVO(userMapper.selectById(UserContext.currentUserId()));
    }

    public UserVO update(UserUpdateRequest request) {
        // 1. 只更新传了值的字段，昵称不允许改成空
        User user = userMapper.selectById(UserContext.currentUserId());
        if (user == null) {
            throw new BizException(Result.CODE_UNAUTHORIZED, "请先登录");
        }
        if (StringUtils.hasText(request.getNickname())) {
            // 昵称会展示给其他用户，明确违规的不允许使用
            contentSecurityService.assertTextSafe(user.getId(), request.getNickname());
            user.setNickname(request.getNickname().trim());
        }
        if (StringUtils.hasText(request.getAvatarUrl())) {
            user.setAvatarUrl(request.getAvatarUrl());
        }
        // 2. 落库
        userMapper.updateById(user);
        return toVO(user);
    }

    private UserVO toVO(User user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        return vo;
    }
}

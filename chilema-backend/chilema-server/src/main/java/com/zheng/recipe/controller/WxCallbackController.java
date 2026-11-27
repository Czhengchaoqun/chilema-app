package com.zheng.recipe.controller;

import com.zheng.recipe.service.ContentSecurityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @className WxCallbackController
 * @description 接收微信消息推送，目前只处理图片内容安全检测的异步结果
 * @author zhengchaoqun
 * @date 2026/11/27 15:56
 */
@Slf4j
@RestController
@RequestMapping("/api/wx/callback")
@RequiredArgsConstructor
public class WxCallbackController {

    private static final String SUCCESS = "success";

    private final ContentSecurityService contentSecurityService;

    /**
     * 在微信后台保存消息推送配置时，微信会发一次 GET 来验证地址：签名正确就原样返回 echostr
     */
    @GetMapping
    public ResponseEntity<String> verify(@RequestParam(required = false) String signature,
                                         @RequestParam(required = false) String timestamp,
                                         @RequestParam(required = false) String nonce,
                                         @RequestParam(required = false) String echostr) {
        if (!contentSecurityService.verifySignature(signature, timestamp, nonce)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("invalid signature");
        }
        return ResponseEntity.ok(echostr);
    }

    /**
     * 接收事件推送。消息推送需配置为"明文模式 + JSON 格式"
     */
    @PostMapping
    public ResponseEntity<String> receive(@RequestParam(required = false) String signature,
                                          @RequestParam(required = false) String timestamp,
                                          @RequestParam(required = false) String nonce,
                                          @RequestBody(required = false) String body) {
        // 1. 这个地址是公开的，必须校验签名，否则任何人都能伪造"图片违规"来删除别人的图片
        if (!contentSecurityService.verifySignature(signature, timestamp, nonce)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("invalid signature");
        }
        // 2. 处理失败也返回 success：微信收不到 success 会反复重推，而问题已经记在日志里
        try {
            if (body != null) {
                contentSecurityService.handleMediaCheckCallback(body);
            }
        } catch (Exception e) {
            log.error("处理微信回调异常, body={}", body, e);
        }
        return ResponseEntity.ok(SUCCESS);
    }
}

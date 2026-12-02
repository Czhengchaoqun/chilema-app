package com.zheng.recipe.controller;

import com.zheng.recipe.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * @className ThumbController
 * @description 按需生成并返回图片的缩略图，供列表页使用
 * @author zhengchaoqun
 * @date 2026/11/27 16:58
 */
@RestController
@RequiredArgsConstructor
public class ThumbController {

    private final FileService fileService;

    /**
     * 把图片地址里的 /files/ 换成 /files/thumb/ 就是它的缩略图地址。
     * 路径变量用正则限定为"8 位日期 / 32 位十六进制文件名.图片扩展名"（从其他平台导入的图片文件名前面多一个 imp_），其他形式一律匹配不到，无法用来读取任意文件。
     * 和 /files/** 一样不需要登录：小程序的 image 组件加载图片时带不了 token
     */
    @GetMapping("/files/thumb/{day:\\d{8}}/{name:(?:imp_)?[0-9a-f]{32}\\.(?:jpg|jpeg|png|gif|webp)}")
    public ResponseEntity<Resource> thumb(@PathVariable String day, @PathVariable String name) {
        Path file = fileService.thumbnail(day + "/" + name);
        if (file == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = new FileSystemResource(file);
        return ResponseEntity.ok()
                // 文件名是随机生成的，内容不会变，可以让客户端长期缓存
                .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
                .contentType(MediaTypeFactory.getMediaType(resource).orElse(MediaType.IMAGE_JPEG))
                .body(resource);
    }
}

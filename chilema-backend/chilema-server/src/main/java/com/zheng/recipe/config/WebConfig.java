package com.zheng.recipe.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * @className WebConfig
 * @description 注册登录拦截器，并把本地图片目录映射为 /files/** 静态资源
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    private final AppProperties appProperties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                // 登录接口还没有 token；微信回调由签名校验保护，不走用户登录态
                .excludePathPatterns("/api/auth/**", "/api/wx/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 图片要被小程序 <image> 直接加载，无法携带 token，因此 /files/** 不走登录拦截
        String location = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize().toUri().toString();
        registry.addResourceHandler("/files/**").addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}

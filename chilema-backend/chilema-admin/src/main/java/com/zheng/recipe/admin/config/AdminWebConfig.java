package com.zheng.recipe.admin.config;

import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.format.DateTimeFormatter;

/**
 * @className AdminWebConfig
 * @description 注册后台登录拦截器，并统一时间的输出格式
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Configuration
@RequiredArgsConstructor
public class AdminWebConfig implements WebMvcConfigurer {

    private final AdminAuthInterceptor adminAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminAuthInterceptor)
                .addPathPatterns("/admin/api/**")
                .excludePathPatterns("/admin/api/login");
    }

    /**
     * 后台页面直接展示时间，统一输出成"年-月-日 时:分"，不用在每个出参上单独标注。
     * 必须是静态方法：拦截器依赖 ObjectMapper，而本配置类又依赖拦截器，非静态会形成循环依赖
     */
    @Bean
    public static Jackson2ObjectMapperBuilderCustomizer localDateTimeFormat() {
        return builder -> builder.serializers(new LocalDateTimeSerializer(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
    }
}

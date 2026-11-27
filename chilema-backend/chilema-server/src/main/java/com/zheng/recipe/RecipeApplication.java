package com.zheng.recipe;

import com.zheng.recipe.config.AppProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * @className RecipeApplication
 * @description 菜谱小程序后端服务启动入口
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@SpringBootApplication
@MapperScan("com.zheng.recipe.mapper")
@EnableConfigurationProperties(AppProperties.class)
public class RecipeApplication {

    public static void main(String[] args) {
        SpringApplication.run(RecipeApplication.class, args);
    }
}

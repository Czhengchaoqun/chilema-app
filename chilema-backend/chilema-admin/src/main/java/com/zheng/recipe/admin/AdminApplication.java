package com.zheng.recipe.admin;

import com.zheng.recipe.admin.config.AdminProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * @className AdminApplication
 * @description 管理后台服务启动入口，独立于小程序后端部署
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@SpringBootApplication(scanBasePackages = {"com.zheng.recipe.admin", "com.zheng.recipe.common"})
@MapperScan("com.zheng.recipe.mapper")
@EnableConfigurationProperties(AdminProperties.class)
public class AdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminApplication.class, args);
    }
}

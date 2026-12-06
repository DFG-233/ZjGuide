package com.zjguide.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 页面路由配置：无业务逻辑的静态页在此登记，避免为占位页写空控制器。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("index");
        registry.addViewController("/ladder").setViewName("ladder");
        registry.addViewController("/build").setViewName("build");
        registry.addViewController("/ai").setViewName("ai");
        registry.addViewController("/login").setViewName("login");
        // 注意：/register 已由 AuthController 接管，不能再在此登记，否则会与控制器冲突
    }
}

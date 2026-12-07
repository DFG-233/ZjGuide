package com.zjguide.config;

import com.zjguide.web.interceptor.AdminInterceptor;
import com.zjguide.web.interceptor.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置：页面路由与权限拦截。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LoginInterceptor loginInterceptor;
    private final AdminInterceptor adminInterceptor;

    public WebConfig(LoginInterceptor loginInterceptor, AdminInterceptor adminInterceptor) {
        this.loginInterceptor = loginInterceptor;
        this.adminInterceptor = adminInterceptor;
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("index");
        registry.addViewController("/ladder").setViewName("ladder");
        registry.addViewController("/build").setViewName("build");
        // 注意：/login、/register、/ai 已由控制器接管，不能再在此登记，否则会与控制器冲突
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 管理员拦截先注册：/admin/** 同时匹配登录规则时，应由更严格的规则生效
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/admin/**")
                .order(0);

        registry.addInterceptor(loginInterceptor)
                .addPathPatterns(
                        "/ai", "/ai/**",
                        "/api/ai/**",
                        "/my/**",
                        "/api/build/**",
                        "/api/favorite/**")
                // 静态资源与登录注册页本身不拦截
                .excludePathPatterns(
                        "/css/**", "/js/**", "/images/**", "/favicon.ico",
                        "/login", "/register",
                        "/error");
    }
}

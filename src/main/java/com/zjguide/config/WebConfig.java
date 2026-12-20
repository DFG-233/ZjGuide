package com.zjguide.config;

import com.zjguide.web.interceptor.AdminInterceptor;
import com.zjguide.web.interceptor.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置：权限拦截。
 *
 * <p><strong>不使用 addViewController 注册页面</strong>：
 * 那些路径不经过 @ControllerAdvice，currentUser 不会被注入，
 * 导航栏就无法显示登录状态。所有页面统一由控制器处理。</p>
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
                        "/error",
                        // B02 攒机实时试算：只读无副作用，攒机页游客可选件查看，需游客可用
                        "/api/build/check",
                        // B06 一键改配候选预览：只读无副作用，攒机页游客可用
                        "/api/build/swap-options");
    }
}

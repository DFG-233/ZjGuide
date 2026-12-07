package com.zjguide.web.interceptor;

import com.zjguide.common.RequestPathSupport;
import com.zjguide.service.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 登录拦截：保护需要登录才能访问的路径。
 *
 * <p>两类响应：</p>
 * <ul>
 *   <li>页面请求：重定向到登录页，并携带 returnUrl 供登录后回跳</li>
 *   <li>接口请求：直接返回 401 JSON，不做重定向（前端无法处理 302）</li>
 * </ul>
 *
 * <p>未登录的接口请求必须在进入业务代码前被拦下，
 * 保证 AI 调用等操作不会产生日志、不消耗模型额度（FR-AI-01）。</p>
 */
@Component
public class LoginInterceptor implements HandlerInterceptor {

    private final CurrentUserService currentUserService;

    public LoginInterceptor(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (currentUserService.getCurrentUser().isPresent()) {
            return true;
        }

        if (RequestPathSupport.isApiRequest(request)) {
            writeUnauthorized(response);
            return false;
        }

        response.sendRedirect(request.getContextPath() + "/login?returnUrl=" + encodeReturnUrl(request));
        return false;
    }

    /** 接口未登录：返回与全局异常处理一致的结构。 */
    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"请先登录\",\"data\":null}");
    }

    /**
     * 构造回跳地址：只保留路径与查询串，不含协议与主机。
     *
     * <p>这样即使原始请求是完整 URL，也不会引入站外地址。最终还会被
     * ReturnUrlResolver 再校验一次。</p>
     */
    private String encodeReturnUrl(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        String query = request.getQueryString();
        String target = (query == null || query.isEmpty()) ? path : path + "?" + query;
        return UriUtils.encodeQueryParam(target, StandardCharsets.UTF_8);
    }
}

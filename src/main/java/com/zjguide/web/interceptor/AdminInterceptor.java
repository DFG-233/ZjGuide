package com.zjguide.web.interceptor;

import com.zjguide.common.RequestPathSupport;
import com.zjguide.service.CurrentUserService;
import com.zjguide.service.dto.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * 管理员拦截：保护 /admin/** 路径。
 *
 * <p>三种情况分开处理（FR-AD-01）：</p>
 * <ul>
 *   <li>游客：页面跳登录页，接口返回 401</li>
 *   <li>普通用户：页面与接口都返回 403，不跳登录（已经登录了，跳转会造成困惑）</li>
 *   <li>管理员：放行</li>
 * </ul>
 *
 * <p>管理接口不做"仅隐藏按钮"的前端防护，权限在本层强制校验（NFR-03 双重校验）。</p>
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private final CurrentUserService currentUserService;

    public AdminInterceptor(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        Optional<LoginUser> currentUser = currentUserService.getCurrentUser();
        boolean isApi = RequestPathSupport.isApiRequest(request);

        if (currentUser.isEmpty()) {
            if (isApi) {
                writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, 401, "请先登录");
            } else {
                response.sendRedirect(request.getContextPath() + "/login?returnUrl=" + encodeReturnUrl(request));
            }
            return false;
        }

        if (!currentUser.get().isAdmin()) {
            if (isApi) {
                writeJson(response, HttpServletResponse.SC_FORBIDDEN, 403, "没有访问权限");
            } else {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("text/html;charset=UTF-8");
                response.getWriter().write("<h1>403 没有访问权限</h1>");
            }
            return false;
        }

        return true;
    }

    private void writeJson(HttpServletResponse response, int httpStatus, int code, String message)
            throws IOException {
        response.setStatus(httpStatus);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"code\":" + code + ",\"message\":\"" + message + "\",\"data\":null}");
    }

    private String encodeReturnUrl(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return UriUtils.encodeQueryParam(path, StandardCharsets.UTF_8);
    }
}

package com.zjguide.common;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 请求类型判断。
 *
 * <p>集中定义"这是接口还是页面"，避免拦截器与异常处理器各写一套判断导致行为不一致。</p>
 */
public final class RequestPathSupport {

    private RequestPathSupport() {
    }

    /** 是否为接口请求：需要返回 JSON 而不是 HTML 页面。 */
    public static boolean isApiRequest(String uri) {
        return uri.startsWith("/api/") || uri.startsWith("/admin/api/");
    }

    public static boolean isApiRequest(HttpServletRequest request) {
        return isApiRequest(request.getRequestURI());
    }

    /** 是否为静态资源请求，不应被鉴权拦截。 */
    public static boolean isStaticResource(String uri) {
        return uri.startsWith("/css/")
                || uri.startsWith("/js/")
                || uri.startsWith("/images/")
                || uri.equals("/favicon.ico");
    }
}

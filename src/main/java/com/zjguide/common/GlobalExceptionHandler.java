package com.zjguide.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 统一异常处理。
 *
 * <p>接口请求（/api、/admin/api 前缀）返回 ApiResponse；页面请求返回错误页，
 * 避免用户看到默认 Whitelabel 报错页。</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public Object handleBusiness(BusinessException ex, HttpServletRequest request) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(toHttpStatus(ex.getCode()))
                    .body(ApiResponse.fail(ex.getCode(), ex.getMessage()));
        }
        ModelAndView view = new ModelAndView("error/business");
        view.addObject("message", ex.getMessage());
        view.setStatus(toHttpStatus(ex.getCode()));
        return view;
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public Object handleValidation(Exception ex, HttpServletRequest request) {
        String message = "请求参数不合法";
        if (ex instanceof MethodArgumentNotValidException manv
                && manv.getBindingResult().getFieldError() != null) {
            message = manv.getBindingResult().getFieldError().getDefaultMessage();
        } else if (ex instanceof BindException be && be.getFieldError() != null) {
            message = be.getFieldError().getDefaultMessage();
        }
        if (isApiRequest(request)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.fail(ErrorCode.BAD_REQUEST, message));
        }
        ModelAndView view = new ModelAndView("error/business");
        view.addObject("message", message);
        view.setStatus(HttpStatus.BAD_REQUEST);
        return view;
    }

    /**
     * 访问不存在的页面或静态资源：必须返回 404，不能落到兜底的 500。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public Object handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        if (isApiRequest(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.fail(ErrorCode.NOT_FOUND, "请求的资源不存在"));
        }
        if (isStaticResource(request)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        ModelAndView view = new ModelAndView("error/business");
        view.addObject("message", "页面不存在，请检查地址是否正确");
        view.setStatus(HttpStatus.NOT_FOUND);
        return view;
    }

    @ExceptionHandler(Exception.class)
    public Object handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("未处理异常：{} {}", request.getMethod(), request.getRequestURI(), ex);
        if (isApiRequest(request)) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.fail(ErrorCode.SERVER_ERROR, "服务器开小差了，请稍后重试"));
        }
        ModelAndView view = new ModelAndView("error/business");
        view.addObject("message", "服务器开小差了，请稍后重试");
        view.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        return view;
    }

    private boolean isStaticResource(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/css/") || uri.startsWith("/js/") || uri.startsWith("/images/") || uri.equals("/favicon.ico");
    }

    private boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/api/") || uri.startsWith("/admin/api/");
    }

    private HttpStatus toHttpStatus(int code) {
        return switch (code) {
            case ErrorCode.UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case ErrorCode.FORBIDDEN -> HttpStatus.FORBIDDEN;
            case ErrorCode.BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case ErrorCode.NOT_FOUND -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
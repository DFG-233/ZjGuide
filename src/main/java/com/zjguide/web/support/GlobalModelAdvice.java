package com.zjguide.web.support;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 向所有页面模型注入当前登录用户。
 *
 * <p>导航栏需要三种状态（未登录 / 普通用户 / 管理员），
 * 若由每个控制器自己 addAttribute，既重复又容易漏掉某个页面。</p>
 *
 * <p><strong>为什么直接取 request 而不是用 CurrentUserService</strong>：
 * {@code CurrentUserService} 依赖 {@code RequestContextHolder}，
 * 在 {@code @ModelAttribute} 时机拿不到当前请求（MockMvc 环境下尤为明显）。
 * 这里改为直接接收请求参数，由 Spring 注入，最可靠。</p>
 */
@ControllerAdvice
public class GlobalModelAdvice {

    /** 模板中当前用户变量名。 */
    public static final String CURRENT_USER = "currentUser";

    private static final int STATUS_ENABLED = 1;

    private final AppUserMapper userMapper;

    public GlobalModelAdvice(AppUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * 注入当前用户，未登录时为 null。
     *
     * <p>模板判断 <code>currentUser == null</code> 即可区分登录状态。</p>
     */
    @ModelAttribute(CURRENT_USER)
    public LoginUser currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(SessionKeys.LOGIN_USER_ID);
        if (!(value instanceof Long userId)) {
            return null;
        }
        AppUser user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != STATUS_ENABLED) {
            return null;
        }
        // 昵称为空或全是空白时回退到用户名，避免导航栏显示空白
        String nickname = (user.getNickname() == null || user.getNickname().isBlank())
                ? user.getUsername() : user.getNickname().trim();
        return new LoginUser(user.getId(), user.getUsername(), nickname, user.getRole());
    }
}

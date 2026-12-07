package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.LoginUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

/**
 * 当前登录用户的统一读取入口。
 *
 * <p>全项目只有这里从 Session 取用户，其他模块一律调用本类，不要自己读 Session 属性。
 * 将来若要加缓存或改存储方式，只需改这里。</p>
 *
 * <p>Session 只存用户 id，用户信息每次查库。这样用户在后台被禁用或改角色能立即生效，
 * 避免"Session 里还是旧状态"的不一致问题。</p>
 */
@Service
public class CurrentUserService {

    private static final int STATUS_ENABLED = 1;

    private final AppUserMapper userMapper;

    public CurrentUserService(AppUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * 读取当前登录用户。
     *
     * @return 未登录、Session 无 id、或用户已被删除/禁用时返回 empty
     */
    public Optional<LoginUser> getCurrentUser() {
        Long userId = getCurrentUserId();
        if (userId == null) {
            return Optional.empty();
        }

        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            // Session 还在但用户已被删除，按未登录处理
            return Optional.empty();
        }
        if (user.getStatus() == null || user.getStatus() != STATUS_ENABLED) {
            // 登录后被管理员禁用，同样视为未登录
            return Optional.empty();
        }

        return Optional.of(new LoginUser(user.getId(), user.getUsername(),
                user.getNickname(), user.getRole()));
    }

    /**
     * 取当前用户，未登录抛 401。
     *
     * @throws BusinessException 未登录时抛出，code = UNAUTHORIZED
     */
    public LoginUser requireLogin() {
        return getCurrentUser().orElseThrow(() ->
                new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录"));
    }

    /**
     * 取当前用户 id，未登录返回 null。
     *
     * <p>用于页面渲染等允许匿名访问的场景；需要强制登录请用 {@link #requireLogin()}。</p>
     */
    public Long getCurrentUserId() {
        HttpSession session = currentSession();
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(SessionKeys.LOGIN_USER_ID);
        return value instanceof Long id ? id : null;
    }

    /** 当前请求的 Session；非 Web 线程（如定时任务）返回 null。 */
    private HttpSession currentSession() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        return attrs.getRequest().getSession(false);
    }
}

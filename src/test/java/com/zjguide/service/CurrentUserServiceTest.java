package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 当前用户读取测试。
 */
@SpringBootTest
@Transactional
class CurrentUserServiceTest {

    @Autowired
    private CurrentUserService currentUserService;

    @Autowired
    private AppUserMapper userMapper;

    private AppUser createUser(String username, int status) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPasswordHash("x");
        u.setNickname(username);
        u.setRole("USER");
        u.setStatus(status);
        userMapper.insert(u);
        return u;
    }

    /** 绑定一个携带指定 session 的模拟请求。 */
    private void bindSession(MockHttpSession session) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (session != null) {
            request.setSession(session);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private void clearContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void noSessionShouldReturnEmpty() {
        try {
            bindSession(null);
            assertTrue(currentUserService.getCurrentUser().isEmpty());
            assertNull(currentUserService.getCurrentUserId());
        } finally {
            clearContext();
        }
    }

    @Test
    void loggedInShouldReturnUser() {
        AppUser user = createUser("alice", 1);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        try {
            bindSession(session);
            Optional<LoginUser> found = currentUserService.getCurrentUser();
            assertTrue(found.isPresent());
            assertEquals("alice", found.get().username());
            assertEquals(user.getId(), currentUserService.getCurrentUserId());
        } finally {
            clearContext();
        }
    }

    @Test
    void deletedUserShouldReturnEmpty() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, 999999L);

        try {
            bindSession(session);
            assertTrue(currentUserService.getCurrentUser().isEmpty(),
                    "Session 存在但用户已删除，应安全降级为未登录");
        } finally {
            clearContext();
        }
    }

    @Test
    void disabledUserShouldReturnEmpty() {
        AppUser user = createUser("banned", 0);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, user.getId());

        try {
            bindSession(session);
            assertTrue(currentUserService.getCurrentUser().isEmpty(),
                    "登录后被禁用，应视为未登录");
        } finally {
            clearContext();
        }
    }

    @Test
    void requireLoginShouldThrowWhenAnonymous() {
        try {
            bindSession(null);
            assertThrows(BusinessException.class, () -> currentUserService.requireLogin());
        } finally {
            clearContext();
        }
    }

    @Test
    void wrongAttributeTypeShouldBeIgnored() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, "not-a-long");

        try {
            bindSession(session);
            assertNull(currentUserService.getCurrentUserId(), "类型不符应返回 null 而不是抛出异常");
        } finally {
            clearContext();
        }
    }
}

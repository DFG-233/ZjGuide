package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.LoginCommand;
import com.zjguide.service.dto.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登录认证测试。
 */
@SpringBootTest
@Transactional
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /** 构造一个可直接登录的用户。 */
    private AppUser createUser(String username, String rawPassword, int status) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setNickname(username);
        user.setRole("USER");
        user.setStatus(status);
        userMapper.insert(user);
        return user;
    }

    @Test
    void correctCredentialsShouldReturnLoginUser() {
        AppUser created = createUser("alice", "secret123", 1);

        LoginUser loginUser = authService.authenticate(new LoginCommand("alice", "secret123"));

        assertEquals(created.getId(), loginUser.id());
        assertEquals("alice", loginUser.username());
        assertEquals("USER", loginUser.role());
        assertFalse(loginUser.isAdmin());
    }

    @Test
    void wrongPasswordShouldFail() {
        createUser("bob", "secret123", 1);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("bob", "wrongPassword")));
        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, ex.getMessage());
    }

    @Test
    void unknownUserShouldFail() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("nobody", "secret123")));
        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, ex.getMessage());
    }

    /**
     * 安全关键用例：账号不存在与密码错误必须返回完全相同的提示，
     * 否则攻击者可据此枚举出哪些账号存在。
     */
    @Test
    void unknownUserAndWrongPasswordShouldShareIdenticalMessage() {
        createUser("carol", "secret123", 1);

        String wrongPassword = assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("carol", "bad")))
                .getMessage();
        String unknownUser = assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("ghost", "bad")))
                .getMessage();

        assertEquals(wrongPassword, unknownUser,
                "用户不存在与密码错误必须返回相同文案，防止账号枚举");
    }

    /** 被禁用账号的提示也必须与密码错误一致。 */
    @Test
    void disabledUserShouldShareIdenticalMessage() {
        createUser("dave", "secret123", 0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("dave", "secret123")));

        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, ex.getMessage());
    }

    /** 禁用账号即使用户名密码都对也不能登录。 */
    @Test
    void disabledUserShouldNotLoginEvenWithCorrectPassword() {
        createUser("erin", "secret123", 0);

        assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("erin", "secret123")));
    }

    @Test
    void usernameWithSpacesShouldStillLogin() {
        createUser("frank", "secret123", 1);

        LoginUser loginUser = authService.authenticate(new LoginCommand("  frank  ", "secret123"));

        assertEquals("frank", loginUser.username());
    }

    @Test
    void blankCredentialsShouldFail() {
        assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand("", "")));
        assertThrows(BusinessException.class,
                () -> authService.authenticate(new LoginCommand(null, null)));
    }

    @Test
    void loginUserShouldNotCarryPassword() {
        createUser("grace", "secret123", 1);

        LoginUser loginUser = authService.authenticate(new LoginCommand("grace", "secret123"));

        assertNotNull(loginUser);
        // LoginUser 是 record，字段固定为 id/username/nickname/role，天然不含密码
        assertEquals(4, LoginUser.class.getRecordComponents().length);
    }

    @Test
    void adminRoleShouldBeRecognized() {
        AppUser admin = new AppUser();
        admin.setUsername("admin1");
        admin.setPasswordHash(passwordEncoder.encode("secret123"));
        admin.setNickname("管理员");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);

        LoginUser loginUser = authService.authenticate(new LoginCommand("admin1", "secret123"));

        assertTrue(loginUser.isAdmin());
    }
}

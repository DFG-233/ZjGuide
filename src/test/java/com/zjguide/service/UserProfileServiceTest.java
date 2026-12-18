package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** U06 资料修改服务测试。 */
@SpringBootTest
@Transactional
class UserProfileServiceTest {

    @Autowired
    private UserService userService;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser user;

    @BeforeEach
    void setUp() {
        user = new AppUser();
        user.setUsername("u06-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname("初始昵称");
        user.setRole("USER");
        user.setStatus(1);
        userMapper.insert(user);
    }

    @Test
    void updateNicknameShouldPersistTrimmedValue() {
        userService.updateNickname(user.getId(), "  新昵称  ");

        assertEquals("新昵称", userMapper.selectById(user.getId()).getNickname());
    }

    @Test
    void blankNicknameShouldBeRejected() {
        assertThrows(BusinessException.class, () -> userService.updateNickname(user.getId(), "   "));
        assertEquals("初始昵称", userMapper.selectById(user.getId()).getNickname());
    }

    @Test
    void nicknameOver50ShouldBeRejected() {
        assertThrows(BusinessException.class, () -> userService.updateNickname(user.getId(), "x".repeat(51)));
    }

    @Test
    void nicknameExactly50ShouldPass() {
        String value = "x".repeat(50);
        userService.updateNickname(user.getId(), value);
        assertEquals(value, userMapper.selectById(user.getId()).getNickname());
    }

    @Test
    void changePasswordShouldRehash() {
        String before = userMapper.selectById(user.getId()).getPasswordHash();

        userService.changePassword(user.getId(), "secret123", "newSecret456");

        String after = userMapper.selectById(user.getId()).getPasswordHash();
        assertNotEquals(before, after);
        assertTrue(after.startsWith("$2"), "应为 BCrypt 密文");
        assertNotEquals("newSecret456", after, "不得存明文");
        assertTrue(passwordEncoder.matches("newSecret456", after));
        assertTrue(!passwordEncoder.matches("secret123", after));
    }

    @Test
    void wrongOldPasswordShouldBeRejected() {
        String before = userMapper.selectById(user.getId()).getPasswordHash();

        assertThrows(BusinessException.class,
                () -> userService.changePassword(user.getId(), "wrong", "newSecret456"));
        assertEquals(before, userMapper.selectById(user.getId()).getPasswordHash());
    }

    @Test
    void sameAsOldPasswordShouldBeRejected() {
        assertThrows(BusinessException.class,
                () -> userService.changePassword(user.getId(), "secret123", "secret123"));
    }

    @Test
    void shortNewPasswordShouldBeRejected() {
        assertThrows(BusinessException.class,
                () -> userService.changePassword(user.getId(), "secret123", "12345"));
    }

    @Test
    void longNewPasswordShouldBeRejected() {
        assertThrows(BusinessException.class,
                () -> userService.changePassword(user.getId(), "secret123", "x".repeat(65)));
    }

    @Test
    void unknownUserShouldReturn404() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> userService.updateNickname(999999L, "昵称"));
        assertEquals(com.zjguide.common.ErrorCode.NOT_FOUND, ex.getCode());
    }

    @Test
    void findByIdShouldReturnUser() {
        assertTrue(userService.findById(user.getId()).isPresent());
        assertTrue(userService.findById(null).isEmpty());
    }
}

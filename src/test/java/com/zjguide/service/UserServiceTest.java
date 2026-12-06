package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.RegisterCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 注册业务测试。使用 H2 内存库，每个用例结束回滚。
 */
@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registerShouldPersistEncodedPassword() {
        Long id = userService.register(new RegisterCommand("alice", "secret123", "爱丽丝"));

        assertNotNull(id);
        AppUser saved = userMapper.selectById(id);
        assertNotNull(saved);
        assertEquals("alice", saved.getUsername());
        assertEquals("爱丽丝", saved.getNickname());
        assertEquals("USER", saved.getRole());
        assertEquals(1, saved.getStatus());

        // 数据库中不得出现明文
        assertNotEquals("secret123", saved.getPasswordHash());
        assertTrue(saved.getPasswordHash().startsWith("$2"), "应为 BCrypt 密文");
        assertTrue(passwordEncoder.matches("secret123", saved.getPasswordHash()));
    }

    @Test
    void registerShouldRejectDuplicateUsername() {
        userService.register(new RegisterCommand("bob", "secret123", null));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> userService.register(new RegisterCommand("bob", "another123", null)));
        assertTrue(ex.getMessage().contains("已被占用"));
    }

    @Test
    void registerShouldDefaultNicknameToUsername() {
        Long id = userService.register(new RegisterCommand("carol", "secret123", "   "));

        AppUser saved = userMapper.selectById(id);
        assertEquals("carol", saved.getNickname());
    }

    @Test
    void registerShouldTrimUsername() {
        Long id = userService.register(new RegisterCommand("  dave  ", "secret123", null));

        AppUser saved = userMapper.selectById(id);
        assertEquals("dave", saved.getUsername());
    }

    @Test
    void samePasswordShouldProduceDifferentHashes() {
        Long first = userService.register(new RegisterCommand("eve", "samePassword", null));
        Long second = userService.register(new RegisterCommand("frank", "samePassword", null));

        String hash1 = userMapper.selectById(first).getPasswordHash();
        String hash2 = userMapper.selectById(second).getPasswordHash();

        // BCrypt 每次加盐不同，相同明文必须得到不同密文
        assertNotEquals(hash1, hash2, "两次相同密码应产生不同密文，证明加盐生效");
        assertTrue(passwordEncoder.matches("samePassword", hash1));
        assertTrue(passwordEncoder.matches("samePassword", hash2));
    }

    @Test
    void registerShouldRejectBlankUsername() {
        assertThrows(BusinessException.class,
                () -> userService.register(new RegisterCommand("   ", "secret123", null)));
    }

    @Test
    void isUsernameTakenShouldReflectDatabase() {
        assertTrue(!userService.isUsernameTaken("grace"));

        userService.register(new RegisterCommand("grace", "secret123", null));

        assertTrue(userService.isUsernameTaken("grace"));
    }
}

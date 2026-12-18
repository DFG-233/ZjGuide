package com.zjguide.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import com.zjguide.service.dto.RegisterCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * 用户相关业务。
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    /** 注册用户的默认角色，不接受外部输入。 */
    private static final String DEFAULT_ROLE = "USER";
    /** 1 表示启用。 */
    private static final int STATUS_ENABLED = 1;

    private final AppUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 注册新用户。
     *
     * @param command 已通过基础格式校验的注册信息
     * @return 新用户 id
     * @throws BusinessException 用户名已被占用时抛出
     */
    @Transactional
    public Long register(RegisterCommand command) {
        // 前后空格不能构成不同用户名
        String username = command.username() == null ? null : command.username().trim();
        if (!StringUtils.hasText(username)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入用户名");
        }

        // 预检查只为给出友好提示；并发下的最终保障是数据库唯一索引
        if (isUsernameTaken(username)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名已被占用，请更换");
        }

        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(command.password()));
        user.setNickname(StringUtils.hasText(command.nickname()) ? command.nickname().trim() : username);
        // 角色与状态由服务端固定，防止请求参数提权
        user.setRole(DEFAULT_ROLE);
        user.setStatus(STATUS_ENABLED);

        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            // 两个请求同时通过预检查时，由唯一索引兜底
            log.warn("注册并发冲突，用户名已存在：{}", username);
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户名已被占用，请更换");
        }

        // 只记录用户名，绝不记录密码
        log.info("新用户注册成功：id={}, username={}", user.getId(), username);
        return user.getId();
    }

    /**
     * 按用户名查询用户。
     *
     * <p>供 AuthService 等需要读取用户信息的场景使用，避免 service 之间互相直连 mapper。</p>
     *
     * @param username 用户名，调用方负责 trim
     * @return 用户，不存在时返回 empty
     */
    public Optional<AppUser> findByUsername(String username) {
        return Optional.ofNullable(userMapper.selectOne(
                Wrappers.<AppUser>lambdaQuery().eq(AppUser::getUsername, username)));
    }

    /** 按 id 查询用户。 */
    public Optional<AppUser> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(userMapper.selectById(id));
    }

    /** 修改昵称（U06）：trim 后 1–50 字符。 */
    @Transactional
    public void updateNickname(Long userId, String nickname) {
        String value = nickname == null ? null : nickname.trim();
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入昵称");
        }
        if (value.length() > 50) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称最多 50 个字符");
        }
        AppUser user = requireById(userId);
        user.setNickname(value);
        userMapper.updateById(user);
        log.info("用户昵称已更新：userId={}", userId);
    }

    /** 修改密码（U06）：必须先校验原密码，新密码不得与原密码相同。 */
    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        AppUser user = requireById(userId);
        if (!StringUtils.hasText(oldPassword)
                || !passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        if (!StringUtils.hasText(newPassword) || newPassword.length() < 6 || newPassword.length() > 64) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "新密码需 6–64 位");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
        // 只记录用户 id，绝不记录密码
        log.info("用户密码已更新：userId={}", userId);
    }

    private AppUser requireById(Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    /** 判断用户名是否已被占用。 */
    public boolean isUsernameTaken(String username) {
        Long count = userMapper.selectCount(
                Wrappers.<AppUser>lambdaQuery().eq(AppUser::getUsername, username));
        return count != null && count > 0;
    }
}
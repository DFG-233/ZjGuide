package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.service.dto.LoginCommand;
import com.zjguide.service.dto.LoginUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 登录认证业务。
 *
 * <p>与 {@link UserService} 的职责区分：UserService 负责用户数据读写，
 * 本类负责认证策略（凭据校验、失败处理、安全约束）。将来增加二次验证等能力时只改本类。</p>
 *
 * <h2>安全约束</h2>
 * <ul>
 *   <li>用户不存在、密码错误、账号被禁用三种情况返回<strong>完全相同的提示</strong>，
 *       不泄露账号是否存在（FR-US-02）。</li>
 *   <li>用户不存在时同样执行一次 BCrypt 比对，拉平响应耗时，避免通过响应时间探测账号。</li>
 *   <li>密码明文不进入任何日志。</li>
 * </ul>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** 统一失败文案。三种失败原因共用，任何改动都会破坏"不暴露账号是否存在"的要求。 */
    public static final String INVALID_CREDENTIALS_MESSAGE = "用户名或密码错误";

    /** 1 表示启用。 */
    private static final int STATUS_ENABLED = 1;

    /**
     * 用户不存在时用于比对的占位密文。
     *
     * <p>其对应明文不可达，目的只是让 BCrypt 完整执行一次，使"用户不存在"与
     * "密码错误"两条路径耗时接近。</p>
     */
    private static final String DUMMY_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoO5pQ0n8WlBqfZ6bXKq3aZ1yZ8yJ0K5uG";

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 校验登录凭据。
     *
     * @param command 登录入参
     * @return 登录成功时的用户信息
     * @throws BusinessException 凭据无效或账号被禁用，提示统一为"用户名或密码错误"
     */
    public LoginUser authenticate(LoginCommand command) {
        String username = command.username() == null ? "" : command.username().trim();
        String rawPassword = command.password() == null ? "" : command.password();

        Optional<AppUser> found = userService.findByUsername(username);

        if (found.isEmpty()) {
            // 刻意执行一次比对，使耗时与密码错误路径一致
            passwordEncoder.matches(rawPassword, DUMMY_HASH);
            log.info("登录失败：账号不存在，username={}", username);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, INVALID_CREDENTIALS_MESSAGE);
        }

        AppUser user = found.get();
        boolean passwordMatched = passwordEncoder.matches(rawPassword, user.getPasswordHash());

        if (!passwordMatched) {
            log.info("登录失败：密码不匹配，username={}", username);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, INVALID_CREDENTIALS_MESSAGE);
        }

        // 密码校验通过后再检查状态，顺序不可颠倒，否则会泄露账号是否存在
        if (user.getStatus() == null || user.getStatus() != STATUS_ENABLED) {
            log.info("登录失败：账号已禁用，username={}", username);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, INVALID_CREDENTIALS_MESSAGE);
        }

        log.info("登录成功：id={}, username={}", user.getId(), user.getUsername());
        return new LoginUser(user.getId(), user.getUsername(), user.getNickname(), user.getRole());
    }
}

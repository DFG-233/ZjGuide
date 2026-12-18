package com.zjguide.web.interceptor;

import com.zjguide.common.SessionKeys;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.domain.mapper.AppUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * 管理员拦截测试：验证 /admin/** 的三级权限。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminInterceptorTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    private AppUser createUser(String username, String role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode("secret123"));
        u.setNickname(username);
        u.setRole(role);
        u.setStatus(1);
        userMapper.insert(u);
        return u;
    }

    @BeforeEach
    void setUp() {
        AppUser normal = createUser("plainuser", "USER");
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());

        AppUser admin = createUser("adminuser", "ADMIN");
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    /** 游客访问管理页：跳登录页。 */
    @Test
    void anonymousAdminPageShouldRedirectToLogin() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnUrl=/admin"));
    }

    /** 普通用户访问管理页：403，不重定向。 */
    @Test
    void normalUserAdminPageShouldReturn403() throws Exception {
        mockMvc.perform(get("/admin").session(userSession))
                .andExpect(status().isForbidden());
    }

    /** 游客访问管理接口：401 JSON。 */
    @Test
    void anonymousAdminApiShouldReturn401() throws Exception {
        mockMvc.perform(post("/admin/api/hardware"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().string(containsString("\"code\":401")));
    }

    /** 普通用户访问管理接口：403 JSON。 */
    @Test
    void normalUserAdminApiShouldReturn403() throws Exception {
        mockMvc.perform(post("/admin/api/hardware").session(userSession))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().string(containsString("\"code\":403")));
    }

    /** 管理员访问 /admin：由 AdminPageController 重定向到仪表盘（X01）。 */
    @Test
    void adminShouldPassInterceptor() throws Exception {
        mockMvc.perform(get("/admin").session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    /** 管理员访问仪表盘页：返回 X01 页面视图。 */
    @Test
    void adminCanOpenDashboardPage() throws Exception {
        mockMvc.perform(get("/admin/dashboard").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(content().string(containsString("仪表盘")));
    }

    /** 普通用户访问仪表盘页：403。 */
    @Test
    void normalUserCannotOpenDashboardPage() throws Exception {
        mockMvc.perform(get("/admin/dashboard").session(userSession))
                .andExpect(status().isForbidden());
    }

    /** 管理员访问兼容规则页：返回 C04 页面视图。 */
    @Test
    void adminCanOpenCompatRulePage() throws Exception {
        mockMvc.perform(get("/admin/compat-rule").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/compat-rule"))
                .andExpect(content().string(containsString("兼容规则管理")));
    }

    /** 普通用户访问兼容规则页：403。 */
    @Test
    void normalUserCannotOpenCompatRulePage() throws Exception {
        mockMvc.perform(get("/admin/compat-rule").session(userSession))
                .andExpect(status().isForbidden());
    }

    /** 游客访问兼容规则页：跳登录页。 */
    @Test
    void anonymousCompatRulePageShouldRedirectToLogin() throws Exception {
        mockMvc.perform(get("/admin/compat-rule"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnUrl=/admin/compat-rule"));
    }
}
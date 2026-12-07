package com.zjguide.web.support;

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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 导航栏渲染测试：验证三种身份状态下显示不同的入口。
 *
 * <p><strong>为什么用真实登录而不是手动塞 Session</strong>：
 * MockMvc 在独立线程执行，手动 new 的 MockHttpSession 与请求上下文中的 Session
 * 不是同一个对象。必须走 POST /login 让容器真实创建会话。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GlobalModelAdviceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        createUser("navuser", "普通昵称", "USER");
        createUser("navadmin", "管理员昵称", "ADMIN");
    }

    private void createUser(String username, String nickname, String role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode("secret123"));
        u.setNickname(nickname);
        u.setRole(role);
        u.setStatus(1);
        userMapper.insert(u);
    }

    /** 通过真实登录流程取得会话。 */
    private MockHttpSession loginAs(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", username)
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session, "登录成功应创建会话");
        return session;
    }

    // ---------- 模型注入 ----------

    @Test
    void anonymousShouldHaveNullCurrentUser() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(model().attribute(GlobalModelAdvice.CURRENT_USER, (Object) null));
    }

    @Test
    void loggedInShouldInjectCurrentUser() throws Exception {
        MockHttpSession session = loginAs("navuser");

        MvcResult result = mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk())
                .andReturn();

        Object currentUser = result.getModelAndView().getModel().get(GlobalModelAdvice.CURRENT_USER);
        assertNotNull(currentUser, "已登录应注入 currentUser");
    }

    // ---------- 未登录：显示登录注册 ----------

    @Test
    void anonymousNavbarShouldShowLoginAndRegister() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("登录")))
                .andExpect(content().string(containsString("注册")))
                .andExpect(content().string(not(containsString("管理后台"))));
    }

    // ---------- 普通用户：显示昵称与退出，无管理入口 ----------

    @Test
    void normalUserNavbarShouldShowNicknameAndLogout() throws Exception {
        MockHttpSession session = loginAs("navuser");

        mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("普通昵称")))
                .andExpect(content().string(containsString("退出")))
                .andExpect(content().string(not(containsString("管理后台"))));
    }

    // ---------- 管理员：额外显示管理后台 ----------

    @Test
    void adminNavbarShouldShowAdminEntry() throws Exception {
        MockHttpSession session = loginAs("navadmin");

        mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("管理员昵称")))
                .andExpect(content().string(containsString("管理后台")))
                .andExpect(content().string(containsString("退出")));
    }

    // ---------- 所有页面都用同一导航 ----------

    @Test
    void allPagesShouldRenderNavbar() throws Exception {
        String[] paths = {"/", "/build", "/ladder"};
        for (String path : paths) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("ZjGuide")));
        }
    }

    @Test
    void loginPageShouldAlsoShowNavbar() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ZjGuide")));
    }

    @Test
    void registerPageShouldAlsoShowNavbar() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ZjGuide")));
    }

    // ---------- 昵称为空时回退到用户名 ----------

    @Test
    void blankNicknameShouldFallbackToUsername() throws Exception {
        AppUser noNickname = new AppUser();
        noNickname.setUsername("nonickname");
        noNickname.setPasswordHash(passwordEncoder.encode("secret123"));
        noNickname.setNickname("   ");
        noNickname.setRole("USER");
        noNickname.setStatus(1);
        userMapper.insert(noNickname);

        MockHttpSession session = loginAs("nonickname");

        mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("nonickname")));
    }

    // ---------- 退出后不显示用户信息 ----------

    @Test
    void afterLogoutShouldShowAnonymousState() throws Exception {
        MockHttpSession session = loginAs("navuser");

        // 确认登录态可见
        mockMvc.perform(get("/").session(session))
                .andExpect(content().string(containsString("普通昵称")));

        // 退出
        mockMvc.perform(post("/logout").session(session))
                .andExpect(status().is3xxRedirection());

        // 退出后同一会话的请求应显示匿名状态
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("普通昵称"))));
    }
}

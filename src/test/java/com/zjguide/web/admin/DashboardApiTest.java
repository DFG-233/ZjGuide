package com.zjguide.web.admin;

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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** X01 仪表盘接口权限测试。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession userSession;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        AppUser normal = newUser("x01user", "USER");
        userSession = new MockHttpSession();
        userSession.setAttribute(SessionKeys.LOGIN_USER_ID, normal.getId());
        AppUser admin = newUser("x01admin", "ADMIN");
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionKeys.LOGIN_USER_ID, admin.getId());
    }

    @Test
    void anonymousShouldGet401() throws Exception {
        mockMvc.perform(get("/admin/api/dashboard/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserShouldGet403() throws Exception {
        mockMvc.perform(get("/admin/api/dashboard/stats").session(userSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminShouldGetStats() throws Exception {
        mockMvc.perform(get("/admin/api/dashboard/stats").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.hardware").exists())
                .andExpect(jsonPath("$.data.hardware.categories.length()").value(9))
                .andExpect(jsonPath("$.data.builds").exists())
                .andExpect(jsonPath("$.data.ai.total").isNumber())
                .andExpect(jsonPath("$.data.tokenCostYuan").exists())
                .andExpect(jsonPath("$.data.priceCoverage").exists())
                .andExpect(jsonPath("$.data.topParts").isArray());
    }

    private AppUser newUser(String prefix, String role) {
        AppUser u = new AppUser();
        u.setUsername(prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        u.setPasswordHash(passwordEncoder.encode("secret123"));
        u.setNickname(prefix);
        u.setRole(role);
        u.setStatus(1);
        userMapper.insert(u);
        return u;
    }
}

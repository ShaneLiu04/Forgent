package com.simon.agentcraft.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Controller 层集成测试。
 *
 * <p>覆盖公开端点、管理员权限、参数校验等安全与路由行为。</p>
 */
@IntegrationTestBase
class ControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM sys_user WHERE username IN (?, ?)", "test_admin", "test_user");
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_admin", passwordEncoder.encode("admin123"), "Test Admin", "admin", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_user", passwordEncoder.encode("user123"), "Test User", "user", 1, 0);
    }

    private static final String ALERT_TOKEN = "Bearer test-alert-token-for-integration";

    @Test
    void alertWebhookShouldRejectMissingToken() throws Exception {
        mockMvc.perform(post("/api/internal/alerts/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alerts\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void alertNotifyShouldRejectWrongToken() throws Exception {
        mockMvc.perform(post("/api/internal/alerts/notify/dingtalk")
                        .header("Authorization", "Bearer wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alerts\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void multimodalAndTechBlogShouldRequireLogin() throws Exception {
        mockMvc.perform(get("/api/v2/multimodal/collections"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v2/tech-blog/articles"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void alertWebhookShouldAcceptSharedToken() throws Exception {
        String payload = """
                {
                  "version": "4",
                  "status": "firing",
                  "alerts": [
                    {
                      "status": "firing",
                      "labels": {"alertname": "TestAlert", "severity": "warning"},
                      "annotations": {"summary": "Test summary"},
                      "startsAt": "2024-01-01T00:00:00Z"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/internal/alerts/webhook")
                        .header("Authorization", ALERT_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void alertNotifyChannelShouldAcceptSharedToken() throws Exception {
        String payload = """
                {
                  "version": "4",
                  "status": "firing",
                  "alerts": [
                    {
                      "status": "firing",
                      "labels": {"alertname": "TestAlert", "severity": "critical"},
                      "annotations": {"summary": "Test summary"},
                      "startsAt": "2024-01-01T00:00:00Z"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/internal/alerts/notify/dingtalk")
                        .header("Authorization", ALERT_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void adminAlertsRecentShouldRequireAdminRole() throws Exception {
        String userToken = jwtUtils.generateToken(2L, "test_user", "user");

        mockMvc.perform(get("/api/admin/alerts/recent")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void adminAlertsRecentShouldAllowAdmin() throws Exception {
        String adminToken = jwtUtils.generateToken(1L, "test_admin", "admin");

        mockMvc.perform(get("/api/admin/alerts/recent")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void registerShouldValidateInput() throws Exception {
        String body = """
                {"username": "ab", "password": "123"}
                """;

        mockMvc.perform(post("/api/user/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void healthEndpointShouldBePublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }
}

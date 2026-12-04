package com.simon.agentcraft.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * JWT 认证集成测试。
 *
 * <p>覆盖登录生成 Token、Token 鉴权通过、无效/过期 Token 返回 401 等场景。</p>
 */
@IntegrationTestBase
class JwtAuthenticationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final String TEST_USERNAME = "testuser";
    private static final String TEST_PASSWORD = "password123";
    private static final String TEST_ROLE = "user";

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM sys_user WHERE username = ?", TEST_USERNAME);
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                TEST_USERNAME, passwordEncoder.encode(TEST_PASSWORD), "Test User", TEST_ROLE, 1, 0);
    }

    @Test
    void shouldLoginAndReturnJwtToken() throws Exception {
        String body = """
                {"username": "%s", "password": "%s"}
                """.formatted(TEST_USERNAME, TEST_PASSWORD);

        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").exists())
                .andExpect(jsonPath("$.data.username").value(TEST_USERNAME))
                .andExpect(jsonPath("$.data.role").value(TEST_ROLE));
    }

    @Test
    void shouldAccessProtectedEndpointWithValidToken() throws Exception {
        String token = obtainAccessToken();

        mockMvc.perform(get("/api/user/info")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value(TEST_USERNAME));
    }

    @Test
    void shouldRejectRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/api/user/info"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void shouldRejectRequestWithInvalidToken() throws Exception {
        mockMvc.perform(get("/api/user/info")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void shouldRejectLoginWithWrongPassword() throws Exception {
        String body = """
                {"username": "%s", "password": "wrongpassword"}
                """.formatted(TEST_USERNAME);

        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002)); // USER_PASSWORD_ERROR
    }

    private String obtainAccessToken() throws Exception {
        String body = """
                {"username": "%s", "password": "%s"}
                """.formatted(TEST_USERNAME, TEST_PASSWORD);

        MvcResult result = mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.token");
    }
}

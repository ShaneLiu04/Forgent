package com.simon.agentcraft.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.entity.dto.AuditExportRequestDTO;
import com.simon.agentcraft.entity.dto.AuditQueryDTO;
import com.simon.agentcraft.integration.IntegrationTestBase;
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
 * AuditController 集成测试
 */
@IntegrationTestBase
class AuditControllerIntegrationTest {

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

    private static final Long ADMIN_USER_ID = 201L;
    private static final Long NORMAL_USER_ID = 202L;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM qa_message");
        jdbcTemplate.update("DELETE FROM qa_conversation");
        jdbcTemplate.update("DELETE FROM sys_user WHERE username IN (?, ?)", "test_admin", "test_user");

        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ADMIN_USER_ID, "test_admin", passwordEncoder.encode("admin123"), "Test Admin", "admin", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?, ?)",
                NORMAL_USER_ID, "test_user", passwordEncoder.encode("user123"), "Test User", "user", 1, 0);

        // 为普通用户创建会话与消息
        jdbcTemplate.update(
                "INSERT INTO qa_conversation (id, user_id, title, kb_ids, message_count, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                10L, NORMAL_USER_ID, "测试会话", "[1,2]", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO qa_message (id, conversation_id, role, content, sources, is_fallback, feedback, response_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                100L, 10L, "assistant", "审计测试回答内容", "[{\"name\":\"doc1\"}]", 0, 1, 800);
    }

    @Test
    void adminShouldQueryAuditMessages() throws Exception {
        String token = jwtUtils.generateToken(ADMIN_USER_ID, "test_admin", "admin");

        mockMvc.perform(get("/api/admin/audit/messages")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", NORMAL_USER_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].contentPreview").value("审计测试回答内容"))
                .andExpect(jsonPath("$.data.records[0].sourcesCount").value(1));
    }

    @Test
    void adminShouldExportCsv() throws Exception {
        String token = jwtUtils.generateToken(ADMIN_USER_ID, "test_admin", "admin");

        AuditExportRequestDTO dto = new AuditExportRequestDTO();
        dto.setFormat("csv");
        AuditQueryDTO filters = new AuditQueryDTO();
        filters.setUserId(NORMAL_USER_ID);
        dto.setFilters(filters);

        mockMvc.perform(post("/api/admin/audit/export")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String disposition = result.getResponse().getHeader("Content-Disposition");
                    org.assertj.core.api.Assertions.assertThat(disposition).contains("attachment");
                    org.assertj.core.api.Assertions.assertThat(disposition).contains(".csv");
                });
    }

    @Test
    void normalUserShouldBeForbidden() throws Exception {
        String token = jwtUtils.generateToken(NORMAL_USER_ID, "test_user", "user");

        mockMvc.perform(get("/api/admin/audit/messages")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }
}

package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.integration.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TraceController 集成测试
 */
@IntegrationTestBase
class TraceControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final Long OWNER_USER_ID = 101L;
    private static final Long OTHER_USER_ID = 102L;
    private static final Long CONVERSATION_ID = 10L;
    private static final Long MESSAGE_ID = 100L;
    private static final String CRAFT_ID = "craft-trace-test";

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM craft WHERE craft_id = ?", CRAFT_ID);
        jdbcTemplate.update("DELETE FROM qa_message WHERE id = ?", MESSAGE_ID);
        jdbcTemplate.update("DELETE FROM qa_conversation WHERE id = ?", CONVERSATION_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", OWNER_USER_ID, OTHER_USER_ID);

        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?, ?)",
                OWNER_USER_ID, "trace_owner", passwordEncoder.encode("pass123"), "Owner", "user", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?, ?)",
                OTHER_USER_ID, "trace_other", passwordEncoder.encode("pass123"), "Other", "user", 1, 0);

        jdbcTemplate.update(
                "INSERT INTO qa_conversation (id, user_id, title, kb_ids, message_count, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                CONVERSATION_ID, OWNER_USER_ID, "Trace会话", "[1]", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO qa_message (id, conversation_id, role, content, sources, provenance, agent_trace, mcp_calls, reflection_log, is_fallback, feedback, response_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                MESSAGE_ID, CONVERSATION_ID, "assistant", "完整回答内容",
                "[{\"name\":\"doc1\"}]",
                "[{\"sentence\":\"s1\"}]",
                "[{\"step\":1,\"thought\":\"think\"}]",
                "[{\"tool\":\"search\"}]",
                "[{\"check\":\"ok\"}]",
                0, 1, 1200);

        jdbcTemplate.update(
                "INSERT INTO craft (craft_id, user_id, goal, execution_mode, status, trace, agents, tools, token_used, elapsed_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                CRAFT_ID, OWNER_USER_ID, "测试目标", "SIMPLE", "COMPLETED",
                "[{\"event\":\"done\"}]",
                "[{\"agent\":\"planner\"}]",
                "[{\"tool\":\"search\"}]",
                500, 3000);
    }

    @Test
    void ownerShouldGetMessageTrace() throws Exception {
        String token = jwtUtils.generateToken(OWNER_USER_ID, "trace_owner", "user");

        mockMvc.perform(get("/api/v2/chat/trace/{messageId}", MESSAGE_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.messageId").value(MESSAGE_ID))
                .andExpect(jsonPath("$.data.role").value("assistant"))
                .andExpect(jsonPath("$.data.agentTrace[0].step").value(1))
                .andExpect(jsonPath("$.data.retrievalSummary.responseTime").value(1200));
    }

    @Test
    void otherUserShouldNotAccessMessageTrace() throws Exception {
        String token = jwtUtils.generateToken(OTHER_USER_ID, "trace_other", "user");

        mockMvc.perform(get("/api/v2/chat/trace/{messageId}", MESSAGE_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void ownerShouldGetCraftTrace() throws Exception {
        String token = jwtUtils.generateToken(OWNER_USER_ID, "trace_owner", "user");

        mockMvc.perform(get("/api/craft/{craftId}/trace", CRAFT_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.craftId").value(CRAFT_ID))
                .andExpect(jsonPath("$.data.goal").value("测试目标"))
                .andExpect(jsonPath("$.data.trace[0].event").value("done"));
    }

    @Test
    void otherUserShouldNotAccessCraftTrace() throws Exception {
        String token = jwtUtils.generateToken(OTHER_USER_ID, "trace_other", "user");

        mockMvc.perform(get("/api/craft/{craftId}/trace", CRAFT_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }
}

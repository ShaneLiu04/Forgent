package com.simon.agentcraft.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.abtest.dto.AbExperimentDTO;
import com.simon.agentcraft.abtest.dto.AbExperimentVariantDTO;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.integration.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A/B 实验管理控制器集成测试
 *
 * <p>覆盖实验 CRUD、启停、指标接口以及 ADMIN 权限校验。</p>
 */
@IntegrationTestBase
class AbExperimentControllerIntegrationTest {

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

    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM ab_experiment_event");
        jdbcTemplate.update("DELETE FROM ab_experiment_variant");
        jdbcTemplate.update("DELETE FROM ab_experiment");
        jdbcTemplate.update("DELETE FROM sys_user WHERE username IN (?, ?)", "test_admin", "test_user");
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_admin", passwordEncoder.encode("admin123"), "Test Admin", "admin", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_user", passwordEncoder.encode("user123"), "Test User", "user", 1, 0);

        adminToken = jwtUtils.generateToken(1L, "test_admin", "admin");
        userToken = jwtUtils.generateToken(2L, "test_user", "user");
    }

    @Test
    void shouldRejectNonAdminAccess() throws Exception {
        mockMvc.perform(get("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void shouldCreateAndListExperiment() throws Exception {
        AbExperimentDTO dto = buildExperimentDto("prompt");

        mockMvc.perform(post("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isNumber());

        mockMvc.perform(get("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].name").value("test-prompt-experiment"))
                .andExpect(jsonPath("$.data[0].status").value("draft"));
    }

    @Test
    void shouldStartPauseAndCompleteExperiment() throws Exception {
        AbExperimentDTO dto = buildExperimentDto("model");

        String response = mockMvc.perform(post("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Long experimentId = objectMapper.readTree(response).get("data").asLong();

        mockMvc.perform(post("/api/admin/ab-experiments/{id}/start", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("running"));

        mockMvc.perform(post("/api/admin/ab-experiments/{id}/pause", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("paused"));

        mockMvc.perform(post("/api/admin/ab-experiments/{id}/complete", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("completed"));
    }

    @Test
    void shouldUpdateExperiment() throws Exception {
        AbExperimentDTO dto = buildExperimentDto("rag_param");

        String response = mockMvc.perform(post("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Long experimentId = objectMapper.readTree(response).get("data").asLong();

        AbExperimentDTO update = buildExperimentDto("rag_param");
        update.setName("updated-name");

        mockMvc.perform(put("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("updated-name"));
    }

    @Test
    void shouldDeleteExperiment() throws Exception {
        AbExperimentDTO dto = buildExperimentDto("prompt");

        String response = mockMvc.perform(post("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Long experimentId = objectMapper.readTree(response).get("data").asLong();

        mockMvc.perform(delete("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/admin/ab-experiments/{id}", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void shouldGetMetrics() throws Exception {
        AbExperimentDTO dto = buildExperimentDto("model");

        String response = mockMvc.perform(post("/api/admin/ab-experiments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Long experimentId = objectMapper.readTree(response).get("data").asLong();

        mockMvc.perform(get("/api/admin/ab-experiments/{id}/metrics", experimentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.experimentId").value(experimentId));
    }

    private AbExperimentDTO buildExperimentDto(String type) {
        AbExperimentDTO dto = new AbExperimentDTO();
        dto.setName("test-" + type + "-experiment");
        dto.setType(type);
        dto.setTrafficPercent(50);

        AbExperimentVariantDTO control = new AbExperimentVariantDTO();
        control.setName("control");
        control.setWeight(50);
        control.setStatus("active");

        AbExperimentVariantDTO treatment = new AbExperimentVariantDTO();
        treatment.setName("treatment");
        treatment.setWeight(50);
        treatment.setStatus("active");
        if ("model".equals(type)) {
            treatment.setModelName("qwen-turbo");
            treatment.setTemperature(0.5);
        } else if ("prompt".equals(type)) {
            treatment.setPromptTemplate("knowledge_qa_v1");
        } else if ("rag_param".equals(type)) {
            treatment.setRagParamOverrides("{\"rag.vector_top_k\": 5}");
        }

        dto.setVariants(List.of(control, treatment));
        return dto;
    }
}

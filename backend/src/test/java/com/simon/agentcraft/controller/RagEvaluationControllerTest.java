package com.simon.agentcraft.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.entity.RagEvalDataset;
import com.simon.agentcraft.entity.dto.RagEvalDatasetCreateDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionBatchDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionDTO;
import com.simon.agentcraft.entity.dto.RagEvalRunRequestDTO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.RagEvalMetricsVO;
import com.simon.agentcraft.entity.vo.RagEvalResultVO;
import com.simon.agentcraft.entity.vo.RagEvalRunVO;
import com.simon.agentcraft.integration.IntegrationTestBase;
import com.simon.agentcraft.service.RagEvaluationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RagEvaluationController 集成测试
 *
 * <p>使用 H2 内存库与 MockMvc，RagEvaluationService 通过 @MockitoBean 替换，
 * 验证 ADMIN 鉴权与端点行为。</p>
 */
@IntegrationTestBase
class RagEvaluationControllerTest {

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

    @MockitoBean
    private RagEvaluationService ragEvaluationService;

    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM sys_user WHERE username IN (?, ?)", "test_admin", "test_user");
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_admin", passwordEncoder.encode("admin123"), "Test Admin", "admin", 1, 0);
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, password, nickname, role, status, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                "test_user", passwordEncoder.encode("user123"), "Test User", "user", 1, 0);

        adminToken = jwtUtils.generateToken(1L, "test_admin", "admin");
        userToken = jwtUtils.generateToken(2L, "test_user", "user");

        RagEvalDataset dataset = new RagEvalDataset();
        dataset.setId(1L);
        dataset.setName("测试数据集");
        dataset.setStatus("active");

        RagEvalRunVO runVo = new RagEvalRunVO();
        runVo.setRunId("run123");
        runVo.setDatasetId(1L);
        runVo.setStatus("completed");
        runVo.setTotalQuestions(2);
        runVo.setCompletedQuestions(2);
        runVo.setCreateTime(LocalDateTime.now());
        RagEvalMetricsVO metrics = new RagEvalMetricsVO();
        metrics.setRecallAtK(List.of(0.5, 0.5, 1.0));
        metrics.setMrr(1.0);
        metrics.setAnswerRelevance(4.5);
        metrics.setFaithfulness(4.0);
        metrics.setContextPrecision(0.8);
        metrics.setAverageLatencyMs(1200.0);
        runVo.setMetrics(metrics);

        RagEvalResultVO resultVo = new RagEvalResultVO();
        resultVo.setQuestionId(1L);
        resultVo.setQuery("测试问题");
        resultVo.setGeneratedAnswer("测试答案");
        resultVo.setRetrievedChunkIds(List.of("chunk-1"));
        resultVo.setMetrics(Map.of("mrr", 1.0));

        PageVO<RagEvalResultVO> pageVo = new PageVO<>();
        pageVo.setTotal(1L);
        pageVo.setPages(1L);
        pageVo.setCurrent(1L);
        pageVo.setSize(20L);
        pageVo.setRecords(List.of(resultVo));

        when(ragEvaluationService.listDatasets()).thenReturn(List.of(dataset));
        when(ragEvaluationService.createDataset(any(RagEvalDatasetCreateDTO.class))).thenReturn(1L);
        when(ragEvaluationService.getDatasetDetail(1L)).thenReturn(Map.of("dataset", dataset, "questions", List.of()));
        when(ragEvaluationService.runEvaluation(any(RagEvalRunRequestDTO.class))).thenReturn("run123");
        when(ragEvaluationService.getRun("run123")).thenReturn(runVo);
        when(ragEvaluationService.getRunResults("run123", 1, 20)).thenReturn(pageVo);
        when(ragEvaluationService.exportRunResults("run123", "csv")).thenReturn("qid,query\n1,test".getBytes());
        when(ragEvaluationService.exportRunResults("run123", "json")).thenReturn("[]".getBytes());
    }

    @Test
    void listDatasetsShouldReturnSuccess() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/datasets")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].name").value("测试数据集"));
    }

    @Test
    void createDatasetShouldReturnSuccess() throws Exception {
        RagEvalDatasetCreateDTO dto = new RagEvalDatasetCreateDTO();
        dto.setName("新数据集");
        dto.setDescription("描述");

        mockMvc.perform(post("/api/admin/rag-eval/datasets")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(1));
    }

    @Test
    void getDatasetDetailShouldReturnSuccess() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/datasets/1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.dataset.name").value("测试数据集"));
    }

    @Test
    void addQuestionsShouldReturnSuccess() throws Exception {
        RagEvalQuestionBatchDTO dto = new RagEvalQuestionBatchDTO();
        RagEvalQuestionDTO question = new RagEvalQuestionDTO();
        question.setQuery("如何配置权限");
        question.setExpectedAnswer("需要配置角色");
        question.setExpectedChunkIds(List.of("chunk-1"));
        question.setRelevantKbIds(List.of(1L));
        dto.setQuestions(List.of(question));

        mockMvc.perform(post("/api/admin/rag-eval/datasets/1/questions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void runEvaluationShouldReturnRunId() throws Exception {
        RagEvalRunRequestDTO dto = new RagEvalRunRequestDTO();
        dto.setDatasetId(1L);

        mockMvc.perform(post("/api/admin/rag-eval/runs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("run123"));
    }

    @Test
    void getRunShouldReturnMetrics() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/runs/run123")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.runId").value("run123"))
                .andExpect(jsonPath("$.data.metrics.mrr").value(1.0));
    }

    @Test
    void getRunResultsShouldReturnPage() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/runs/run123/results")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].questionId").value(1));
    }

    @Test
    void exportCsvShouldReturnFile() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/runs/run123/export")
                        .param("format", "csv")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8)))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"rag-eval-run123.csv\""));
    }

    @Test
    void exportJsonShouldReturnJson() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/runs/run123/export")
                        .param("format", "json")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().string("[]"));
    }

    @Test
    void adminEndpointsShouldRejectNonAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/datasets")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void adminEndpointsShouldRejectAnonymous() throws Exception {
        mockMvc.perform(get("/api/admin/rag-eval/datasets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }
}

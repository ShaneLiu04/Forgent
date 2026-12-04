package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.RagEvalDataset;
import com.simon.agentcraft.entity.dto.RagEvalDatasetCreateDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionBatchDTO;
import com.simon.agentcraft.entity.dto.RagEvalRunRequestDTO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.RagEvalResultVO;
import com.simon.agentcraft.entity.vo.RagEvalRunVO;
import com.simon.agentcraft.service.RagEvaluationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * RAG 评测平台管理控制器
 *
 * <p>所有端点仅限 ADMIN 角色访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/rag-eval")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class RagEvaluationController {

    private final RagEvaluationService ragEvaluationService;

    /**
     * 获取数据集列表
     * GET /api/admin/rag-eval/datasets
     */
    @GetMapping("/datasets")
    public Result<List<RagEvalDataset>> listDatasets() {
        return Result.success(ragEvaluationService.listDatasets());
    }

    /**
     * 创建数据集
     * POST /api/admin/rag-eval/datasets
     */
    @PostMapping("/datasets")
    public Result<Long> createDataset(@Valid @RequestBody RagEvalDatasetCreateDTO dto) {
        Long datasetId = ragEvaluationService.createDataset(dto);
        log.info("[RagEvaluationController] 创建评测数据集: datasetId={}", datasetId);
        return Result.success(datasetId);
    }

    /**
     * 获取数据集详情（含问题列表）
     * GET /api/admin/rag-eval/datasets/{datasetId}
     */
    @GetMapping("/datasets/{datasetId}")
    public Result<Map<String, Object>> getDatasetDetail(@PathVariable Long datasetId) {
        return Result.success(ragEvaluationService.getDatasetDetail(datasetId));
    }

    /**
     * 批量添加问题
     * POST /api/admin/rag-eval/datasets/{datasetId}/questions
     */
    @PostMapping("/datasets/{datasetId}/questions")
    public Result<Void> addQuestions(@PathVariable Long datasetId,
                                     @Valid @RequestBody RagEvalQuestionBatchDTO dto) {
        ragEvaluationService.addQuestions(datasetId, dto);
        log.info("[RagEvaluationController] 批量添加评测问题: datasetId={}, count={}",
                datasetId, dto.getQuestions() != null ? dto.getQuestions().size() : 0);
        return Result.success();
    }

    /**
     * 获取评测运行记录列表
     * GET /api/admin/rag-eval/runs
     */
    @GetMapping("/runs")
    public Result<List<RagEvalRunVO>> listRuns() {
        return Result.success(ragEvaluationService.listRuns());
    }

    /**
     * 启动评测运行
     * POST /api/admin/rag-eval/runs
     */
    @PostMapping("/runs")
    public Result<String> runEvaluation(@Valid @RequestBody RagEvalRunRequestDTO dto) {
        String runId = ragEvaluationService.runEvaluation(dto);
        log.info("[RagEvaluationController] 启动评测运行: runId={}", runId);
        return Result.success(runId);
    }

    /**
     * 获取运行记录详情
     * GET /api/admin/rag-eval/runs/{runId}
     */
    @GetMapping("/runs/{runId}")
    public Result<RagEvalRunVO> getRun(@PathVariable String runId) {
        return Result.success(ragEvaluationService.getRun(runId));
    }

    /**
     * 分页获取运行结果明细
     * GET /api/admin/rag-eval/runs/{runId}/results?page=1&size=20
     */
    @GetMapping("/runs/{runId}/results")
    public Result<PageVO<RagEvalResultVO>> getRunResults(
            @PathVariable String runId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        return Result.success(ragEvaluationService.getRunResults(runId, page, size));
    }

    /**
     * 导出运行结果
     * GET /api/admin/rag-eval/runs/{runId}/export?format=csv
     */
    @GetMapping("/runs/{runId}/export")
    public ResponseEntity<byte[]> exportRunResults(
            @PathVariable String runId,
            @RequestParam(value = "format", defaultValue = "csv") String format) {
        byte[] data = ragEvaluationService.exportRunResults(runId, format);
        String filename = "rag-eval-" + runId + "." + format.toLowerCase();
        MediaType mediaType = "json".equalsIgnoreCase(format)
                ? MediaType.APPLICATION_JSON
                : new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(mediaType)
                .body(data);
    }
}

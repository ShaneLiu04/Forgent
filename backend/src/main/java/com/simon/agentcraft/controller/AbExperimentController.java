package com.simon.agentcraft.controller;

import com.simon.agentcraft.abtest.dto.AbExperimentDTO;
import com.simon.agentcraft.abtest.service.AbExperimentService;
import com.simon.agentcraft.abtest.vo.AbExperimentMetricsVO;
import com.simon.agentcraft.abtest.vo.AbExperimentVO;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * A/B 实验管理控制器
 *
 * <p>提供 Prompt / 模型 / RAG 参数三类 A/B 实验的 CRUD、启停与指标查询。
 * 所有端点仅限 ADMIN 角色访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/ab-experiments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AbExperimentController {

    private final AbExperimentService abExperimentService;
    private final UserService userService;

    /**
     * 获取实验列表
     * GET /api/admin/ab-experiments
     */
    @GetMapping
    public Result<List<AbExperimentVO>> listExperiments() {
        return Result.success(abExperimentService.listExperiments());
    }

    /**
     * 获取实验详情
     * GET /api/admin/ab-experiments/{id}
     */
    @GetMapping("/{id}")
    public Result<AbExperimentVO> getExperiment(@PathVariable Long id) {
        return Result.success(abExperimentService.getExperiment(id));
    }

    /**
     * 创建实验
     * POST /api/admin/ab-experiments
     */
    @PostMapping
    public Result<Long> createExperiment(@Valid @RequestBody AbExperimentDTO dto) {
        Long operatorId = userService.getCurrentUserId();
        Long experimentId = abExperimentService.createExperiment(dto, operatorId);
        log.info("[AbExperimentController] 创建实验: id={}", experimentId);
        return Result.success(experimentId);
    }

    /**
     * 更新实验
     * PUT /api/admin/ab-experiments/{id}
     */
    @PutMapping("/{id}")
    public Result<Void> updateExperiment(@PathVariable Long id,
                                         @Valid @RequestBody AbExperimentDTO dto) {
        abExperimentService.updateExperiment(id, dto);
        log.info("[AbExperimentController] 更新实验: id={}", id);
        return Result.success();
    }

    /**
     * 删除实验
     * DELETE /api/admin/ab-experiments/{id}
     */
    @DeleteMapping("/{id}")
    public Result<Void> deleteExperiment(@PathVariable Long id) {
        abExperimentService.deleteExperiment(id);
        log.info("[AbExperimentController] 删除实验: id={}", id);
        return Result.success();
    }

    /**
     * 启动实验
     * POST /api/admin/ab-experiments/{id}/start
     */
    @PostMapping("/{id}/start")
    public Result<Void> startExperiment(@PathVariable Long id) {
        abExperimentService.startExperiment(id);
        return Result.success();
    }

    /**
     * 暂停实验
     * POST /api/admin/ab-experiments/{id}/pause
     */
    @PostMapping("/{id}/pause")
    public Result<Void> pauseExperiment(@PathVariable Long id) {
        abExperimentService.pauseExperiment(id);
        return Result.success();
    }

    /**
     * 完成实验
     * POST /api/admin/ab-experiments/{id}/complete
     */
    @PostMapping("/{id}/complete")
    public Result<Void> completeExperiment(@PathVariable Long id) {
        abExperimentService.completeExperiment(id);
        return Result.success();
    }

    /**
     * 获取实验指标
     * GET /api/admin/ab-experiments/{id}/metrics
     */
    @GetMapping("/{id}/metrics")
    public Result<AbExperimentMetricsVO> getMetrics(@PathVariable Long id) {
        return Result.success(abExperimentService.getMetrics(id));
    }
}

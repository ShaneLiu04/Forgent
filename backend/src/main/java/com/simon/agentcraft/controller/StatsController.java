package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.service.StatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 数据统计大屏 API
 * <p>所有统计逻辑统一委托给 {@link StatsService}，Controller 仅做参数校验与结果包装。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/stats")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class StatsController {

    private final StatsService statsService;

    /**
     * 总览数据
     * GET /api/v2/stats/overview
     * 返回: 完整的 Dashboard 数据（包含趋势、工具分布、知识库、质量统计等）
     */
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview(
            @RequestParam(value = "timeRange", defaultValue = "week") String timeRange) {
        return Result.success(statsService.getDashboard(timeRange));
    }

    /**
     * 近 N 天问答趋势
     * GET /api/v2/stats/trend?days=7
     * 返回: [{date, count}]
     */
    @GetMapping("/trend")
    public Result<List<Map<String, Object>>> trend(
            @RequestParam(value = "days", defaultValue = "7") Integer days) {
        if (days == null || days < 1 || days > 90) {
            days = 7;
        }
        return Result.success(statsService.getTrend(days));
    }

    /**
     * Tool 调用分布
     * GET /api/v2/stats/tool-distribution
     * 返回: [{name, value, percentage, status}]
     */
    @GetMapping("/tool-distribution")
    public Result<List<Map<String, Object>>> toolDistribution() {
        return Result.success(statsService.getToolDistribution());
    }

    /**
     * 热门知识库排行（Top 10）
     * GET /api/v2/stats/hot-kb
     * 返回: [{kbId, kbName, queryCount, status}]
     */
    @GetMapping("/hot-kb")
    public Result<List<Map<String, Object>>> hotKb() {
        return Result.success(statsService.getHotKb());
    }

    /**
     * 平均响应时间统计
     * GET /api/v2/stats/response-time
     * 返回: {avgResponseTimeMs, minResponseTimeMs, maxResponseTimeMs, sampleCount}
     */
    @GetMapping("/response-time")
    public Result<Map<String, Object>> responseTime() {
        return Result.success(statsService.getResponseTimeStats());
    }
}

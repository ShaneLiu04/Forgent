package com.simon.agentcraft.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.config.LlmCostProperties;
import com.simon.agentcraft.entity.LlmBudget;
import com.simon.agentcraft.entity.LlmUsageLog;
import com.simon.agentcraft.mapper.LlmBudgetMapper;
import com.simon.agentcraft.mapper.LlmUsageLogMapper;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.LlmCostTrackingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * LLM 成本追踪服务实现
 * 支持 Token 估算、成本计算、预算检查与预警
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LlmCostTrackingServiceImpl implements LlmCostTrackingService {

    private final LlmUsageLogMapper usageLogMapper;
    private final LlmBudgetMapper budgetMapper;
    private final LlmCostProperties costProperties;
    private final MetricsService metricsService;

    /** 默认月度预算（元） */
    private static final BigDecimal DEFAULT_MONTHLY_BUDGET = new BigDecimal("100.00");
    /** 默认预警阈值（80%），可被 llm.cost.alert-threshold 覆盖 */
    private static final BigDecimal DEFAULT_ALERT_THRESHOLD = new BigDecimal("0.80");

    @Override
    @Transactional
    public void recordUsage(Long userId, String sessionId, Long conversationId, String model,
                            long inputTokens, long outputTokens, long durationMs, String queryType) {
        // 计算成本
        BigDecimal cost = calculateCost(model, inputTokens, outputTokens);

        // 写入调用日志
        LlmUsageLog usageLog = new LlmUsageLog();
        usageLog.setUserId(userId);
        usageLog.setSessionId(sessionId);
        usageLog.setConversationId(conversationId);
        usageLog.setModel(model);
        usageLog.setInputTokens((int) inputTokens);
        usageLog.setOutputTokens((int) outputTokens);
        usageLog.setTotalTokens((int) (inputTokens + outputTokens));
        usageLog.setCost(cost);
        usageLog.setDurationMs((int) durationMs);
        usageLog.setQueryType(queryType);
        usageLogMapper.insert(usageLog);
        log.info("[LLM成本追踪] 用户 {} 调用模型 {}，输入 {} tokens，输出 {} tokens，成本 {} {}，耗时 {}ms",
                userId, model, inputTokens, outputTokens, cost, costProperties.getCurrency(), durationMs);

        // 更新用户预算
        updateBudget(userId, cost);

        // 埋点 Prometheus 指标
        metricsService.count(MetricsService.LLM_TOKEN_USAGE, inputTokens + outputTokens,
                "model", model, "userId", String.valueOf(userId));
        metricsService.count(MetricsService.LLM_COST_TOTAL, cost.doubleValue(),
                "model", model, "userId", String.valueOf(userId));
    }

    @Override
    public BigDecimal calculateCost(String model, long inputTokens, long outputTokens) {
        Map<String, LlmCostProperties.ModelPrice> models = costProperties.getModels();
        LlmCostProperties.ModelPrice price = models.getOrDefault(model, models.get("qwen-plus"));
        if (price == null) {
            log.warn("[LLM成本追踪] 未找到模型 {} 的定价配置，成本按 0 计算", model);
            return BigDecimal.ZERO;
        }

        // 单价为每千 Token，需除以 1000
        BigDecimal inputCost = price.getInputPrice()
                .multiply(BigDecimal.valueOf(inputTokens))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        BigDecimal outputCost = price.getOutputPrice()
                .multiply(BigDecimal.valueOf(outputTokens))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        return inputCost.add(outputCost);
    }

    @Override
    public boolean checkBudget(Long userId) {
        LlmBudget budget = budgetMapper.selectOne(
                new LambdaQueryWrapper<LlmBudget>().eq(LlmBudget::getUserId, userId));
        if (budget == null || budget.getMonthlyBudget() == null) {
            // 无预算限制，默认可继续调用
            return true;
        }
        boolean exceeded = budget.getUsedAmount().compareTo(budget.getMonthlyBudget()) >= 0;
        if (exceeded) {
            log.warn("[LLM预算超限] 用户 {} 已超出月度预算 {}，已用 {}",
                    userId, budget.getMonthlyBudget(), budget.getUsedAmount());
            metricsService.increment(MetricsService.LLM_BUDGET_EXCEEDED,
                    "userId", String.valueOf(userId));
        }
        return !exceeded;
    }

    @Override
    public Map<String, Object> getMonthlyReport(Long userId, int year, int month) {
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        LocalDateTime startTime = start.atStartOfDay();
        LocalDateTime endTime = end.plusDays(1).atStartOfDay();

        List<LlmUsageLog> logs = usageLogMapper.selectList(
                new LambdaQueryWrapper<LlmUsageLog>()
                        .eq(LlmUsageLog::getUserId, userId)
                        .ge(LlmUsageLog::getCreatedAt, startTime)
                        .lt(LlmUsageLog::getCreatedAt, endTime));

        long totalCalls = logs.size();
        long totalInputTokens = logs.stream().mapToLong(LlmUsageLog::getInputTokens).sum();
        long totalOutputTokens = logs.stream().mapToLong(LlmUsageLog::getOutputTokens).sum();
        long totalTokens = totalInputTokens + totalOutputTokens;
        BigDecimal totalCost = logs.stream()
                .map(LlmUsageLog::getCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        double avgDuration = logs.stream().mapToInt(LlmUsageLog::getDurationMs).average().orElse(0.0);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("userId", userId);
        report.put("year", year);
        report.put("month", month);
        report.put("totalCalls", totalCalls);
        report.put("totalInputTokens", totalInputTokens);
        report.put("totalOutputTokens", totalOutputTokens);
        report.put("totalTokens", totalTokens);
        report.put("totalCost", totalCost);
        report.put("averageDurationMs", Math.round(avgDuration));
        report.put("currency", costProperties.getCurrency());
        return report;
    }

    @Override
    public List<Map<String, Object>> getAggregatedByModel(Long userId, LocalDate startDate, LocalDate endDate) {
        LocalDateTime startTime = startDate.atStartOfDay();
        LocalDateTime endTime = endDate.plusDays(1).atStartOfDay();

        List<LlmUsageLog> logs = usageLogMapper.selectList(
                new LambdaQueryWrapper<LlmUsageLog>()
                        .eq(LlmUsageLog::getUserId, userId)
                        .ge(LlmUsageLog::getCreatedAt, startTime)
                        .lt(LlmUsageLog::getCreatedAt, endTime));

        Map<String, List<LlmUsageLog>> byModel = logs.stream()
                .collect(Collectors.groupingBy(LlmUsageLog::getModel));

        List<Map<String, Object>> result = new ArrayList<>();
        byModel.forEach((model, modelLogs) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("model", model);
            item.put("totalCalls", modelLogs.size());
            item.put("totalInputTokens", modelLogs.stream().mapToLong(LlmUsageLog::getInputTokens).sum());
            item.put("totalOutputTokens", modelLogs.stream().mapToLong(LlmUsageLog::getOutputTokens).sum());
            item.put("totalCost", modelLogs.stream()
                    .map(LlmUsageLog::getCost)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            result.add(item);
        });

        // 按调用次数降序排列
        result.sort((a, b) -> Integer.compare((Integer) b.get("totalCalls"), (Integer) a.get("totalCalls")));
        return result;
    }

    /**
     * 更新用户预算（累加已用金额），并检查预警阈值
     */
    private void updateBudget(Long userId, BigDecimal cost) {
        LlmBudget budget = budgetMapper.selectOne(
                new LambdaQueryWrapper<LlmBudget>().eq(LlmBudget::getUserId, userId));
        if (budget == null) {
            // 首次调用，创建默认预算记录
            budget = new LlmBudget();
            budget.setUserId(userId);
            budget.setMonthlyBudget(DEFAULT_MONTHLY_BUDGET);
            budget.setUsedAmount(cost);
            budget.setAlertThreshold(costProperties.getAlertThreshold() != null
                    ? costProperties.getAlertThreshold()
                    : DEFAULT_ALERT_THRESHOLD);
            budget.setResetDate(LocalDate.now().withDayOfMonth(1));
            budgetMapper.insert(budget);
            log.info("[LLM预算] 为用户 {} 初始化默认预算 {} {}", userId, DEFAULT_MONTHLY_BUDGET, costProperties.getCurrency());
        } else {
            budget.setUsedAmount(budget.getUsedAmount().add(cost));
            budget.setUpdatedAt(LocalDateTime.now());
            budgetMapper.updateById(budget);
        }

        // 预警检查：使用率达到阈值时记录日志
        if (budget.getMonthlyBudget() != null && budget.getMonthlyBudget().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal usageRate = budget.getUsedAmount().divide(budget.getMonthlyBudget(), 4, RoundingMode.HALF_UP);
            if (usageRate.compareTo(budget.getAlertThreshold()) >= 0) {
                log.warn("[LLM预算预警] 用户 {} 月度预算使用率已达 {}%，已用 {} / 预算 {}",
                        userId,
                        usageRate.multiply(new BigDecimal("100")).setScale(2, RoundingMode.HALF_UP),
                        budget.getUsedAmount(),
                        budget.getMonthlyBudget());
            }
        }
    }
}

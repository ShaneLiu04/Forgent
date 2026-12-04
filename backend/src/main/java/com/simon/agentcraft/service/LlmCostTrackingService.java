package com.simon.agentcraft.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * LLM 成本追踪服务接口
 * 负责记录 Token 消耗、计算成本、预算检查与统计报告
 */
public interface LlmCostTrackingService {

    /**
     * 记录一次 LLM 调用 usage
     *
     * @param userId         用户 ID
     * @param sessionId      会话 ID
     * @param conversationId 对话 ID
     * @param model          模型名称
     * @param inputTokens    输入 Token 数
     * @param outputTokens   输出 Token 数
     * @param durationMs     耗时（毫秒）
     * @param queryType      查询类型
     */
    void recordUsage(Long userId, String sessionId, Long conversationId, String model,
                     long inputTokens, long outputTokens, long durationMs, String queryType);

    /**
     * 根据模型单价计算成本
     *
     * @param model        模型名称
     * @param inputTokens  输入 Token 数
     * @param outputTokens 输出 Token 数
     * @return 成本（元）
     */
    BigDecimal calculateCost(String model, long inputTokens, long outputTokens);

    /**
     * 检查用户是否超出月度预算
     *
     * @param userId 用户 ID
     * @return true 表示未超出预算（可继续调用），false 表示已超出
     */
    boolean checkBudget(Long userId);

    /**
     * 获取用户月度使用报告
     *
     * @param userId 用户 ID
     * @param year   年份
     * @param month  月份（1-12）
     * @return 月度报告统计
     */
    Map<String, Object> getMonthlyReport(Long userId, int year, int month);

    /**
     * 按模型聚合统计用户在指定日期范围内的使用量
     *
     * @param userId    用户 ID
     * @param startDate 开始日期
     * @param endDate   结束日期
     * @return 按模型聚合的统计列表
     */
    List<Map<String, Object>> getAggregatedByModel(Long userId, LocalDate startDate, LocalDate endDate);
}

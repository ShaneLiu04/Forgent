package com.simon.agentcraft.rl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.entity.LlmUsageLog;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.CraftFeedbackMapper;
import com.simon.agentcraft.mapper.LlmUsageLogMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.metrics.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * RL 反馈收集器（RL Feedback Collector）
 *
 * <p>从以下数据源收集反馈，用于构建 PPO 训练的经验轨迹：</p>
 * <ul>
 *   <li>craft_feedback 表：用户显式反馈</li>
 *   <li>qa_message 表：答案质量（是否 fallback、sources 覆盖率）</li>
 *   <li>llm_usage_log 表：成本和 Token 消耗</li>
 *   <li>MetricsService：系统性能指标</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class RlFeedbackCollector {

    private final CraftFeedbackMapper craftFeedbackMapper;
    private final QaMessageMapper qaMessageMapper;
    private final LlmUsageLogMapper llmUsageLogMapper;
    private final MetricsService metricsService;

    /**
     * 收集单个任务的完整反馈（Episode 级别）
     *
     * @param craftId Craft ID
     * @return 综合反馈数据（用于填充 CraftResult 的 metadata）
     */
    public Map<String, Object> collectEpisodeFeedback(String craftId) {
        log.info("[RlFeedbackCollector] 收集任务反馈: craftId={}", craftId);
        Map<String, Object> feedback = new HashMap<>();

        // ① 用户显式反馈（craft_feedback 表）
        feedback.putAll(collectUserFeedback(craftId));

        // ② 答案质量（qa_message 表）
        feedback.putAll(collectAnswerQuality(craftId));

        // ③ 成本和 Token 消耗（llm_usage_log 表）
        feedback.putAll(collectCostMetrics(craftId));

        // ④ 系统性能指标（MetricsService）
        feedback.putAll(collectSystemMetrics(craftId));

        log.info("[RlFeedbackCollector] 反馈收集完成: craftId={}, keys={}",
                craftId, feedback.keySet());
        return feedback;
    }

    /**
     * 收集用户显式反馈
     */
    private Map<String, Object> collectUserFeedback(String craftId) {
        Map<String, Object> result = new HashMap<>();
        try {
            QueryWrapper<CraftFeedback> wrapper = new QueryWrapper<>();
            wrapper.eq("craft_id", craftId);
            List<CraftFeedback> feedbacks = craftFeedbackMapper.selectList(wrapper);

            if (feedbacks.isEmpty()) {
                result.put("userRating", 0.0); // 无反馈
                result.put("hasExplicitFeedback", false);
            } else {
                double avgRating = feedbacks.stream()
                        .filter(f -> f.getRating() != null)
                        .mapToInt(CraftFeedback::getRating)
                        .average()
                        .orElse(0.0);
                result.put("userRating", avgRating);
                result.put("hasExplicitFeedback", true);
                result.put("feedbackCount", feedbacks.size());

                // 提取评论关键词（简化版）
                String comments = feedbacks.stream()
                        .map(CraftFeedback::getComment)
                        .filter(c -> c != null && !c.isBlank())
                        .collect(Collectors.joining(";"));
                result.put("feedbackComments", comments);
            }
        } catch (Exception e) {
            log.warn("[RlFeedbackCollector] 用户反馈收集失败: {}", e.getMessage());
            result.put("userRating", 0.0);
        }
        return result;
    }

    /**
     * 收集答案质量指标
     */
    private Map<String, Object> collectAnswerQuality(String craftId) {
        Map<String, Object> result = new HashMap<>();
        try {
            QueryWrapper<QaMessage> wrapper = new QueryWrapper<>();
            // 通过会话 ID 关联（craftId 可能映射为 conversationId 或 sessionId）
            wrapper.eq("conversation_id", craftId)
                    .or().eq("agent_trace", craftId);
            List<QaMessage> messages = qaMessageMapper.selectList(wrapper);

            if (messages.isEmpty()) {
                result.put("isFallback", false);
                result.put("sourceCoverage", 0.0);
            } else {
                // 是否命中兜底回答
                long fallbackCount = messages.stream()
                        .filter(m -> m.getIsFallback() != null && m.getIsFallback() == 1)
                        .count();
                result.put("isFallback", fallbackCount > 0);
                result.put("fallbackRate", (double) fallbackCount / messages.size());

                // Sources 覆盖率（简化版：sources 字段非空比例）
                long hasSources = messages.stream()
                        .filter(m -> m.getSources() != null && !m.getSources().isBlank())
                        .count();
                result.put("sourceCoverage", (double) hasSources / messages.size());

                // 平均 Token 消耗
                double avgTokens = messages.stream()
                        .filter(m -> m.getTokensUsed() != null)
                        .mapToInt(QaMessage::getTokensUsed)
                        .average()
                        .orElse(0.0);
                result.put("avgTokensUsed", avgTokens);

                // 平均响应时间
                double avgResponseTime = messages.stream()
                        .filter(m -> m.getResponseTime() != null)
                        .mapToInt(QaMessage::getResponseTime)
                        .average()
                        .orElse(0.0);
                result.put("avgResponseTimeMs", avgResponseTime);

                // 消息反馈（有用/无用）
                long positiveFeedback = messages.stream()
                        .filter(m -> m.getFeedback() != null && m.getFeedback() > 0)
                        .count();
                long negativeFeedback = messages.stream()
                        .filter(m -> m.getFeedback() != null && m.getFeedback() < 0)
                        .count();
                result.put("positiveFeedbackCount", positiveFeedback);
                result.put("negativeFeedbackCount", negativeFeedback);
            }
        } catch (Exception e) {
            log.warn("[RlFeedbackCollector] 答案质量收集失败: {}", e.getMessage());
            result.put("isFallback", false);
            result.put("sourceCoverage", 0.0);
        }
        return result;
    }

    /**
     * 收集成本和 Token 消耗
     */
    private Map<String, Object> collectCostMetrics(String craftId) {
        Map<String, Object> result = new HashMap<>();
        try {
            QueryWrapper<LlmUsageLog> wrapper = new QueryWrapper<>();
            wrapper.eq("session_id", craftId)
                    .or().eq("conversation_id", craftId);
            List<LlmUsageLog> logs = llmUsageLogMapper.selectList(wrapper);

            if (logs.isEmpty()) {
                result.put("totalCost", 0.0);
                result.put("totalTokens", 0);
            } else {
                // 总成本
                double totalCost = logs.stream()
                        .map(l -> l.getCost())
                        .filter(java.util.Objects::nonNull)
                        .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)
                        .doubleValue();
                result.put("totalCost", totalCost);

                // 总 Token 消耗
                int totalTokens = logs.stream()
                        .filter(l -> l.getTotalTokens() != null)
                        .mapToInt(LlmUsageLog::getTotalTokens)
                        .sum();
                result.put("totalTokens", totalTokens);

                // 输入/输出 Token 分布
                int inputTokens = logs.stream()
                        .filter(l -> l.getInputTokens() != null)
                        .mapToInt(LlmUsageLog::getInputTokens)
                        .sum();
                int outputTokens = logs.stream()
                        .filter(l -> l.getOutputTokens() != null)
                        .mapToInt(LlmUsageLog::getOutputTokens)
                        .sum();
                result.put("inputTokens", inputTokens);
                result.put("outputTokens", outputTokens);
                result.put("tokenEfficiency", outputTokens > 0 ? (double) inputTokens / outputTokens : 0.0);

                // 平均调用耗时
                double avgDuration = logs.stream()
                        .filter(l -> l.getDurationMs() != null)
                        .mapToInt(LlmUsageLog::getDurationMs)
                        .average()
                        .orElse(0.0);
                result.put("avgLlmDurationMs", avgDuration);

                // 使用的模型列表
                List<String> models = logs.stream()
                        .map(LlmUsageLog::getModel)
                        .distinct()
                        .collect(Collectors.toList());
                result.put("modelsUsed", models);
                result.put("modelSwitchCount", models.size());
            }
        } catch (Exception e) {
            log.warn("[RlFeedbackCollector] 成本指标收集失败: {}", e.getMessage());
            result.put("totalCost", 0.0);
            result.put("totalTokens", 0);
        }
        return result;
    }

    /**
     * 收集系统性能指标
     */
    private Map<String, Object> collectSystemMetrics(String craftId) {
        Map<String, Object> result = new HashMap<>();
        try {
            // 记录当前任务耗时指标到 Prometheus
            metricsService.increment(MetricsService.CRAFT_EXECUTION_DURATION, "craftId", craftId);

            // 返回简化的系统指标（实际场景中可以从 Micrometer 获取）
            result.put("metricsRecorded", true);
            result.put("metricNames", List.of(
                    MetricsService.CRAFT_EXECUTION_DURATION,
                    MetricsService.CRAFT_STEP_DURATION,
                    MetricsService.LLM_TOKEN_USAGE
            ));
        } catch (Exception e) {
            log.warn("[RlFeedbackCollector] 系统指标收集失败: {}", e.getMessage());
            result.put("metricsRecorded", false);
        }
        return result;
    }
}

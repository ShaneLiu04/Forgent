package com.simon.agentcraft.model;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.metrics.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/**
 * 分层模型策略入口
 *
 * <p>核心流程：</p>
 * <ol>
 *   <li>分析任务复杂度（{@link TaskComplexityAnalyzer}）</li>
 *   <li>选择合适模型（{@link ModelSelector}）</li>
 *   <li>执行生成（使用 {@link ModelManager} 获取 ChatModel）</li>
 *   <li>记录成本和性能指标（{@link MetricsService}）</li>
 * </ol>
 *
 * <p>降级策略：若选择的模型不可用或调用失败，自动降级到下一个 tier 并重试。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HierarchicalModelStrategy {

    private final TaskComplexityAnalyzer complexityAnalyzer;
    private final ModelSelector modelSelector;
    private final ModelManager modelManager;
    private final ModelRegistry modelRegistry;
    private final MetricsService metricsService;

    @Value("${hierarchical-model.enabled:true}")
    private boolean enabled;

    @Value("${hierarchical-model.max-retries:2}")
    private int maxRetries;

    /** 分层模型策略执行耗时指标 */
    private static final String HIERARCHICAL_MODEL_DURATION = "hierarchical.model.duration";
    /** 模型降级次数指标 */
    private static final String HIERARCHICAL_MODEL_DEGRADE = "hierarchical.model.degrade.total";

    /**
     * 执行分层模型策略（流式输出）
     *
     * @param userId         用户ID
     * @param task           任务描述
     * @param taskType       任务类型
     * @param streamCallback 流式回调
     * @return 完整响应文本
     */
    public String execute(String userId, String task, CraftTask.TaskType taskType, Consumer<String> streamCallback) {
        if (!enabled) {
            log.warn("[HierarchicalModelStrategy] 分层模型策略已禁用，跳过执行");
            return null;
        }
        long startTime = System.currentTimeMillis();

        try {
            // 1. 分析任务复杂度
            ModelTier targetTier = complexityAnalyzer.analyze(task);
            if (taskType != null) {
                ModelTier typeTier = complexityAnalyzer.analyzeByTaskType(taskType);
                targetTier = combineTiers(targetTier, typeTier);
            }
            log.info("[HierarchicalModelStrategy] 任务复杂度: tier={}", targetTier);

            // 2. 选择模型并执行（带降级重试）
            return executeWithFallback(userId, task, taskType, targetTier, streamCallback, startTime);

        } catch (Exception e) {
            log.error("[HierarchicalModelStrategy] 执行失败: {}", e.getMessage(), e);
            metricsService.record(HIERARCHICAL_MODEL_DURATION, System.currentTimeMillis() - startTime, "status", "error");
            return null;
        }
    }

    /**
     * 简化的非流式执行
     */
    public String execute(String userId, String task, CraftTask.TaskType taskType) {
        return execute(userId, task, taskType, chunk -> {
            // 非流式模式下忽略回调
        });
    }

    /**
     * 仅选择模型（供外部调用，如 CraftEngine 设置上下文）
     */
    public ModelConfig selectModel(String userId, CraftTask.TaskType taskType, String description, boolean streaming) {
        if (!enabled) {
            return null;
        }
        return modelSelector.selectModel(userId, taskType, description, streaming);
    }

    // ==================== 私有执行方法 ====================

    /**
     * 带降级策略的执行
     */
    private String executeWithFallback(String userId, String task, CraftTask.TaskType taskType,
                                       ModelTier targetTier, Consumer<String> streamCallback, long startTime) {
        ModelTier currentTier = targetTier;
        int retryCount = 0;
        StringBuilder fullResponse = new StringBuilder();

        while (currentTier != null && retryCount < maxRetries) {
            // 选择模型
            ModelConfig config = modelSelector.selectModel(userId, taskType, task, streamCallback != null);
            if (config == null) {
                log.error("[HierarchicalModelStrategy] 无法选择模型，终止执行");
                break;
            }

            // 验证 tier 匹配
            if (config.getTier().getPriority() < currentTier.getPriority()) {
                log.info("[HierarchicalModelStrategy] 模型降级: {} -> {}", targetTier, config.getTier());
                metricsService.increment(HIERARCHICAL_MODEL_DEGRADE, "from", targetTier.name(), "to", config.getTier().name());
            }

            // 获取 ChatModel
            ChatModel chatModel = modelManager.getChatModel(config);
            if (chatModel == null) {
                log.warn("[HierarchicalModelStrategy] 模型 {} 构建失败，尝试降级", config.getModelName());
                currentTier = currentTier.nextLowerTier();
                retryCount++;
                continue;
            }

            // 执行生成
            try {
                fullResponse.setLength(0);
                Prompt prompt = new Prompt(new UserMessage(task));

                chatModel.stream(prompt)
                        .toStream()
                        .forEach(response -> {
                            String text = extractText(response);
                            if (text != null && !text.isBlank()) {
                                fullResponse.append(text);
                                if (streamCallback != null) {
                                    streamCallback.accept(text);
                                }
                            }
                        });

                // 执行成功
                long duration = System.currentTimeMillis() - startTime;
                metricsService.record(HIERARCHICAL_MODEL_DURATION, duration,
                        "model", config.getModelName(), "tier", config.getTier().name(), "status", "success");
                log.info("[HierarchicalModelStrategy] 执行成功: modelName={} tier={} duration={}ms",
                        config.getModelName(), config.getTier(), duration);
                return fullResponse.toString();

            } catch (Exception e) {
                log.warn("[HierarchicalModelStrategy] 模型 {} 执行失败: {}，尝试降级",
                        config.getModelName(), e.getMessage());
                currentTier = currentTier.nextLowerTier();
                retryCount++;
            }
        }

        // 所有重试耗尽
        long duration = System.currentTimeMillis() - startTime;
        metricsService.record(HIERARCHICAL_MODEL_DURATION, duration, "status", "failed");
        log.error("[HierarchicalModelStrategy] 所有重试耗尽，执行失败");
        return null;
    }

    /**
     * 提取响应文本
     */
    private String extractText(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    /**
     * 合并两个 tier，取更高优先级
     */
    private ModelTier combineTiers(ModelTier a, ModelTier b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.getPriority() >= b.getPriority() ? a : b;
    }
}

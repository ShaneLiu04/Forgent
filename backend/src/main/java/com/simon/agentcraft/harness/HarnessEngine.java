package com.simon.agentcraft.harness;

import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.metrics.MetricsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Harness 约束治理引擎
 *
 * <p>统一管理系统中所有 Harness 约束组件，按层级调用并聚合决策结果。</p>
 */
@Slf4j
@Component
public class HarnessEngine {

    private final List<Harness> harnesses;
    private final MetricsService metricsService;

    // 按层级缓存 Harness 列表，避免每次过滤
    private final Map<HarnessLevel, List<Harness>> harnessCache = new ConcurrentHashMap<>();

    public HarnessEngine(List<Harness> harnesses, MetricsService metricsService) {
        this.harnesses = harnesses != null ? harnesses : new ArrayList<>();
        this.metricsService = metricsService;
        for (HarnessLevel level : HarnessLevel.values()) {
            List<Harness> matched = this.harnesses.stream()
                    .filter(h -> h.supports(level))
                    .toList();
            harnessCache.put(level, matched);
            log.info("[HarnessEngine] 层级 {} 注册 {} 个约束", level, matched.size());
        }
    }

    /**
     * 对指定层级执行全部 Harness 判定
     *
     * @param context 执行上下文（需提前设置 level）
     * @return 聚合决策结果
     */
    public HarnessDecision evaluate(HarnessContext context) {
        if (context == null || context.getLevel() == null) {
            log.warn("[HarnessEngine] 上下文或层级为空，默认放行");
            return HarnessDecision.allow("上下文为空，默认放行");
        }

        HarnessLevel level = context.getLevel();
        List<Harness> levelHarnesses = harnessCache.getOrDefault(level, List.of());

        if (levelHarnesses.isEmpty()) {
            return HarnessDecision.allow("该层级无约束");
        }

        HarnessDecision finalDecision = HarnessDecision.allow();
        for (Harness harness : levelHarnesses) {
            try {
                long start = System.currentTimeMillis();
                HarnessDecision decision = harness.evaluate(context);
                metricsService.record(MetricsService.HARNESS_EVALUATION_DURATION,
                        System.currentTimeMillis() - start,
                        "harness", harness.name(),
                        "level", level.name().toLowerCase(),
                        "action", decision.getAction().name().toLowerCase());
                metricsService.increment(MetricsService.HARNESS_DECISION_TOTAL,
                        "harness", harness.name(),
                        "action", decision.getAction().name().toLowerCase());

                log.debug("[HarnessEngine] {} 判定 {} -> {}", harness.name(), level, decision.getAction());

                // 决策优先级：BLOCK > HUMAN > DEGRADE > WARN > ALLOW
                finalDecision = mergeDecision(finalDecision, decision);
                if (finalDecision.getAction() == HarnessAction.BLOCK) {
                    break; // BLOCK 为最高优先级，直接短路
                }
            } catch (Exception e) {
                log.error("[HarnessEngine] {} 判定异常", harness.name(), e);
                metricsService.increment(MetricsService.HARNESS_DECISION_TOTAL,
                        "harness", harness.name(),
                        "action", "error");
            }
        }

        log.info("[HarnessEngine] 层级 {} 最终决策: {}", level, finalDecision.getAction());
        return finalDecision;
    }

    /**
     * 快捷方法：输入层判定
     */
    public HarnessDecision evaluateInput(String craftId, String userId, String goal, String inputText) {
        return evaluate(HarnessContext.forInput(craftId, userId, goal, inputText));
    }

    /**
     * 快捷方法：输出层判定
     */
    public HarnessDecision evaluateOutput(String craftId, String userId, String goal, String outputText) {
        return evaluate(HarnessContext.forOutput(craftId, userId, goal, outputText));
    }

    private HarnessDecision mergeDecision(HarnessDecision current, HarnessDecision next) {
        int priorityCurrent = priorityOf(current.getAction());
        int priorityNext = priorityOf(next.getAction());
        return priorityNext >= priorityCurrent ? next : current;
    }

    private int priorityOf(HarnessAction action) {
        return switch (action) {
            case ALLOW -> 0;
            case WARN -> 1;
            case DEGRADE -> 2;
            case HUMAN -> 3;
            case BLOCK -> 4;
        };
    }
}

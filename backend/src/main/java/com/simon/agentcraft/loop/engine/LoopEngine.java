package com.simon.agentcraft.loop.engine;

import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import com.simon.agentcraft.memory.SharedMemoryBus;
import com.simon.agentcraft.metrics.MetricsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loop 迭代引擎
 *
 * <p>统一管理所有 Loop 组件，按优先级依次调用，并在轮次耗尽时自动熔断。</p>
 */
@Slf4j
@Component
public class LoopEngine {

    private final List<Loop> loops;
    private final MetricsService metricsService;
    private final SharedMemoryBus sharedMemoryBus;

    public LoopEngine(List<Loop> loops, MetricsService metricsService, SharedMemoryBus sharedMemoryBus) {
        this.loops = loops != null ? loops : new ArrayList<>();
        this.metricsService = metricsService;
        this.sharedMemoryBus = sharedMemoryBus;
        log.info("[LoopEngine] 注册 {} 个 Loop 组件", this.loops.size());
    }

    /**
     * 执行一次完整的循环判定
     *
     * @param context 循环上下文
     * @return 最终循环结果
     */
    public LoopOutcome evaluate(LoopContext context) {
        if (context == null) {
            log.warn("[LoopEngine] 上下文为空，默认完成");
            return LoopOutcome.complete("上下文为空");
        }

        context.incrementRound();

        LoopOutcome selectedOutcome = null;
        for (Loop loop : loops) {
            try {
                long start = System.currentTimeMillis();
                LoopOutcome outcome = loop.evaluate(context);
                metricsService.record(MetricsService.LOOP_EVALUATION_DURATION,
                        System.currentTimeMillis() - start,
                        "loop", loop.name(),
                        "status", outcome.getStatus().name().toLowerCase());
                metricsService.increment(MetricsService.LOOP_ROUND_TOTAL,
                        "status", outcome.getStatus().name().toLowerCase(),
                        "loop", loop.name());

                log.debug("[LoopEngine] {} 判定: {}", loop.name(), outcome.getStatus());

                if (outcome.getStatus() != LoopStatus.CONTINUE) {
                    selectedOutcome = outcome;
                    break;
                }
            } catch (Exception e) {
                log.error("[LoopEngine] {} 判定异常", loop.name(), e);
                metricsService.increment(MetricsService.LOOP_ROUND_TOTAL,
                        "status", "error",
                        "loop", loop.name());
            }
        }

        LoopOutcome finalOutcome = selectedOutcome != null
                ? selectedOutcome
                : LoopOutcome.complete("所有 Loop 组件均无需继续迭代");

        // 先判定再熔断：本轮已经 COMPLETE/HUMAN/ABORT 的结果直接采用，只有还需要新一轮时才因轮次耗尽而终止
        if (!finalOutcome.isTerminal() && context.isExhausted()) {
            log.warn("[LoopEngine] Craft {} 循环轮次已耗尽: {}/{}，放弃 {}",
                    context.getCraftId(), context.getCurrentRound(), context.getMaxRounds(), finalOutcome.getStatus());
            metricsService.increment(MetricsService.LOOP_ROUND_TOTAL,
                    "status", "exhausted",
                    "loop", "engine");
            finalOutcome = LoopOutcome.abort("循环轮次耗尽（最后判定: " + finalOutcome.getStatus()
                    + " - " + finalOutcome.getReason() + "）");
        }
        context.recordOutcome(finalOutcome);
        recordLoopTrace(context, finalOutcome);
        return finalOutcome;
    }

    private void recordLoopTrace(LoopContext context, LoopOutcome outcome) {
        if (sharedMemoryBus == null || context.getCraftId() == null) {
            return;
        }
        try {
            Map<String, Object> trace = new java.util.LinkedHashMap<>();
            trace.put("round", context.getCurrentRound());
            trace.put("status", outcome.getStatus().name());
            trace.put("reason", outcome.getReason());
            trace.put("timestamp", System.currentTimeMillis());
            sharedMemoryBus.write(context.getCraftId(),
                    "loop_trace_" + context.getCurrentRound(),
                    trace,
                    SharedMemoryBus.MemoryScope.EPISODIC);
        } catch (Exception e) {
            log.warn("[LoopEngine] 记录 Loop 经验失败: {}", e.getMessage());
        }
    }

    /**
     * 运行带循环的执行逻辑（模板方法）
     */
    public LoopOutcome runLoop(LoopContext context, LoopExecution execution) {
        while (!context.isExhausted()) {
            execution.executeOnce(context);
            LoopOutcome outcome = evaluate(context);
            if (outcome.isTerminal()) {
                return outcome;
            }
        }
        return LoopOutcome.abort("循环轮次耗尽");
    }

    @FunctionalInterface
    public interface LoopExecution {
        void executeOnce(LoopContext context);
    }
}

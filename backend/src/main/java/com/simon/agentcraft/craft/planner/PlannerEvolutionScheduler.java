package com.simon.agentcraft.craft.planner;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Planner 进化调度器
 *
 * <p>使用 {@link Scheduled} 定时触发 Planner 进化（如每天凌晨），
 * 当成功率下降超过阈值时自动触发进化。</p>
 *
 * <p>避免并发进化：使用 AtomicBoolean 锁保证同一时刻只有一个进化任务在执行。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlannerEvolutionScheduler {

    private final SelfEvolvingPlanner selfEvolvingPlanner;
    private final PlannerMetricsCollector metricsCollector;

    /** 成功率触发阈值：低于此值自动触发进化 */
    private static final double SUCCESS_RATE_THRESHOLD = 0.70;

    /** 进化任务锁，防止并发 */
    private final AtomicBoolean evolutionLock = new AtomicBoolean(false);

    /**
     * 定时进化：每天凌晨 3:17 执行（避开高峰期，使用非整点避免任务堆积）
     */
    @Scheduled(cron = "0 17 3 * * ?")
    public void scheduledEvolution() {
        log.info("[PlannerEvolutionScheduler] 定时进化触发");
        triggerEvolution("SCHEDULED");
    }

    /**
     * 阈值检查：每 30 分钟检查一次成功率，低于阈值时触发进化
     */
    @Scheduled(fixedRate = 30 * 60 * 1000)
    public void thresholdCheck() {
        double rate = metricsCollector.getGlobalSuccessRate();
        log.debug("[PlannerEvolutionScheduler] 阈值检查: 当前成功率={}", rate);
        if (rate < SUCCESS_RATE_THRESHOLD) {
            log.warn("[PlannerEvolutionScheduler] 成功率低于阈值 {}，触发进化: rate={}", SUCCESS_RATE_THRESHOLD, rate);
            triggerEvolution("THRESHOLD");
        }
    }

    /**
     * 手动触发进化（对外暴露）
     */
    public boolean manualEvolution() {
        log.info("[PlannerEvolutionScheduler] 手动进化触发");
        return triggerEvolution("MANUAL");
    }

    /**
     * 获取当前全局成功率
     */
    public double getCurrentSuccessRate() {
        return metricsCollector.getGlobalSuccessRate();
    }

    /**
     * 获取当前 Planner 版本
     */
    public int getCurrentPlannerVersion() {
        return selfEvolvingPlanner.getCurrentVersion();
    }

    // ==================== 私有方法 ====================

    private boolean triggerEvolution(String reason) {
        if (!evolutionLock.compareAndSet(false, true)) {
            log.warn("[PlannerEvolutionScheduler] 进化任务已在执行中，跳过本次触发: reason={}", reason);
            return false;
        }
        try {
            return selfEvolvingPlanner.evolve(reason);
        } finally {
            evolutionLock.set(false);
        }
    }
}

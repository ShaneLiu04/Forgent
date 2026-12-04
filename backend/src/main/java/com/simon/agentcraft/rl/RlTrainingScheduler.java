package com.simon.agentcraft.rl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * RL 训练调度器（RL Training Scheduler）
 *
 * <p>使用 Spring {@code @Scheduled} 定时训练（每天凌晨 2:00）。</p>
 * <p>当收集到足够新样本（默认 50 条）时触发训练。</p>
 * <p>训练完成后自动部署新策略到 {@link RlAgent}。</p>
 * <p>使用 {@code @ConditionalOnProperty("agentcraft.rl.enabled")} 控制开关。</p>
 * <p>训练任务在后台线程执行（有界队列），不阻塞主应用。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true", matchIfMissing = false)
public class RlTrainingScheduler {

    private final RlAgent rlAgent;
    private final PpoTrainer ppoTrainer;
    private final RlConfig config;

    /** 后台训练线程池（有界队列 + CallerRunsPolicy） */
    private final ExecutorService trainingExecutor = new ThreadPoolExecutor(
            1, 2,
            60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(16),
            new ThreadFactory() {
                private final AtomicInteger counter = new AtomicInteger(0);
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "rl-training-" + counter.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }
            },
            new ThreadPoolExecutor.CallerRunsPolicy());

    /** 训练锁，防止并发训练 */
    private final Semaphore trainingLock = new Semaphore(1);

    /** 上次训练时的样本数 */
    private volatile int lastTrainingSampleCount = 0;

    /** 上次训练时间 */
    private volatile long lastTrainingTime = 0;

    @PostConstruct
    public void init() {
        log.info("[RlTrainingScheduler] RL 训练调度器初始化完成，enabled=true, minSamples={}, cron='{}'",
                config.getMinSamplesForTraining(), config.getTrainingCron());
    }

    /**
     * 定时训练（每天凌晨 2:00）
     *
     * <p>使用 cron 表达式 {@code 0 0 2 * * ?} 触发。</p>
     */
    @Scheduled(cron = "${agentcraft.rl.training-cron:0 0 2 * * ?}")
    public void scheduledTraining() {
        log.info("[RlTrainingScheduler] 触发定时训练任务");
        tryTraining("scheduled");
    }

    /**
     * 尝试触发训练（检查样本数是否足够）
     *
     * @param triggerType 触发类型（scheduled / manual / auto）
     * @return 是否成功触发训练
     */
    public boolean tryTraining(String triggerType) {
        int currentBufferSize = ppoTrainer.getBufferSize();
        int newSamples = Math.max(0, currentBufferSize - lastTrainingSampleCount);
        int minSamples = config.getMinSamplesForTraining();

        if (newSamples < minSamples) {
            log.info("[RlTrainingScheduler] 样本不足，跳过训练: newSamples={}, minSamples={}, trigger={}",
                    newSamples, minSamples, triggerType);
            return false;
        }

        if (!trainingLock.tryAcquire()) {
            log.warn("[RlTrainingScheduler] 训练任务正在执行，跳过本次触发: trigger={}", triggerType);
            return false;
        }

        trainingExecutor.submit(() -> {
            try {
                log.info("[RlTrainingScheduler] 开始训练: trigger={}, newSamples={}, bufferSize={}",
                        triggerType, newSamples, currentBufferSize);

                // 获取经验缓冲区中的轨迹（简化版：直接使用全部缓冲区内容）
                // 实际生产环境中应使用滑动窗口获取最近样本
                List<Transition> trajectories = collectRecentTrajectories(newSamples);

                // 执行 PPO 训练
                Map<String, Object> metrics = ppoTrainer.train(trajectories);

                // 保存 checkpoint
                ppoTrainer.saveCheckpoint(null);

                // 更新训练状态
                lastTrainingSampleCount = currentBufferSize;
                lastTrainingTime = System.currentTimeMillis();

                log.info("[RlTrainingScheduler] 训练完成: metrics={}, policyTableSize={}",
                        metrics, rlAgent.getPolicySummary().get("policyTableSize"));
            } catch (Exception e) {
                log.error("[RlTrainingScheduler] 训练失败: trigger={}", triggerType, e);
            } finally {
                trainingLock.release();
            }
        });

        return true;
    }

    /**
     * 手动触发训练（管理接口调用）
     *
     * @return 训练任务信息
     */
    public Map<String, Object> manualTraining() {
        boolean triggered = tryTraining("manual");
        return Map.of(
                "triggered", triggered,
                "bufferSize", ppoTrainer.getBufferSize(),
                "lastTrainingSampleCount", lastTrainingSampleCount,
                "lastTrainingTimeMs", lastTrainingTime
        );
    }

    /**
     * 获取训练状态（用于监控接口）
     *
     * @return 训练状态信息
     */
    public Map<String, Object> getTrainingStatus() {
        return Map.of(
                "enabled", true,
                "bufferSize", ppoTrainer.getBufferSize(),
                "lastTrainingSampleCount", lastTrainingSampleCount,
                "lastTrainingTimeMs", lastTrainingTime,
                "isTraining", trainingLock.availablePermits() == 0,
                "policySummary", rlAgent.getPolicySummary(),
                "lastMetrics", ppoTrainer.getLastMetrics()
        );
    }

    /**
     * 收集最近的经验轨迹（从缓冲区）
     *
     * @param count 最近样本数
     * @return 经验轨迹列表
     */
    private List<Transition> collectRecentTrajectories(int count) {
        // 简化实现：PpoTrainer 内部管理缓冲区，此处直接返回空列表
        // 实际生产环境中应从持久化存储（如数据库或 Redis）中获取
        log.debug("[RlTrainingScheduler] 收集最近 {} 条轨迹", count);
        return List.of(); // 由 PpoTrainer 内部使用全局缓冲区
    }
}

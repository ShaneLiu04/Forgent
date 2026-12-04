package com.simon.agentcraft.rl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.alibaba.fastjson2.JSON;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PPO 训练器（Proximal Policy Optimization）
 *
 * <p>实现简化版 PPO 算法：</p>
 * <ul>
 *   <li>收集经验轨迹（trajectory）</li>
 *   <li>计算优势函数（GAE）</li>
 *   <li>裁剪策略更新（Clipped Surrogate Objective）</li>
 *   <li>更新策略网络和价值网络</li>
 * </ul>
 * <p>策略网络使用决策表（非神经网络），保证可解释性和轻量级。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class PpoTrainer {

    private final RlAgent rlAgent;
    private final RlConfig config;

    /** 全局经验回放缓冲区 */
    private final List<Transition> experienceBuffer = new CopyOnWriteArrayList<>();

    /** 训练统计 */
    private final AtomicInteger trainingRound = new AtomicInteger(0);
    private final AtomicInteger totalSamples = new AtomicInteger(0);
    private final Map<String, Object> lastMetrics = new ConcurrentHashMap<>();

    /**
     * 训练一轮（基于收集到的经验轨迹）
     *
     * @param trajectories 经验轨迹列表
     * @return 训练指标
     */
    public Map<String, Object> train(List<Transition> trajectories) {
        boolean replayingBuffer = trajectories == null || trajectories.isEmpty();
        if (replayingBuffer) {
            if (experienceBuffer.isEmpty()) {
                log.warn("[PpoTrainer] 空轨迹且经验缓冲区为空，跳过训练");
                return Map.of("skipped", true, "reason", "empty_trajectories");
            }
            // 使用经验缓冲区中的全部经验进行训练
            trajectories = new ArrayList<>(experienceBuffer);
            log.info("[PpoTrainer] 使用经验缓冲区进行训练: bufferSize={}", trajectories.size());
        }

        int round = trainingRound.incrementAndGet();
        log.info("[PpoTrainer] 开始第 {} 轮训练，样本数: {}", round, trajectories.size());

        // 外部传入的新轨迹才写入缓冲区；回放缓冲区本身时再 addAll 会让样本翻倍
        if (!replayingBuffer) {
            experienceBuffer.addAll(trajectories);
            totalSamples.addAndGet(trajectories.size());
        }

        // 分批训练
        int batchSize = config.getBatchSize();
        int epochs = config.getEpochs();
        double totalLoss = 0.0;
        int batchCount = 0;

        for (int epoch = 0; epoch < epochs; epoch++) {
            // 将经验缓冲区打乱并分批
            List<Transition> shuffled = new ArrayList<>(experienceBuffer);
            java.util.Collections.shuffle(shuffled);

            for (int i = 0; i < shuffled.size(); i += batchSize) {
                List<Transition> batch = shuffled.subList(i, Math.min(i + batchSize, shuffled.size()));

                // 更新策略（RlAgent 内部处理 PPO 裁剪）
                rlAgent.updatePolicy(batch);

                // 计算批次损失（策略损失 + 价值损失）
                double batchLoss = calculateBatchLoss(batch);
                totalLoss += batchLoss;
                batchCount++;
            }
        }

        // 清理旧样本（保持缓冲区大小可控）
        trimExperienceBuffer();

        double avgLoss = batchCount > 0 ? totalLoss / batchCount : 0.0;
        Map<String, Object> policySummary = rlAgent.getPolicySummary();
        Map<String, Object> metrics = new java.util.LinkedHashMap<>();
        metrics.put("round", round);
        metrics.put("totalSamples", totalSamples.get());
        metrics.put("bufferSize", experienceBuffer.size());
        metrics.put("avgLoss", String.format("%.4f", avgLoss));
        metrics.put("epochs", epochs);
        metrics.put("batchSize", batchSize);
        metrics.put("policyTableSize", policySummary == null ? 0 : policySummary.getOrDefault("policyTableSize", 0));
        metrics.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        lastMetrics.clear();
        lastMetrics.putAll(metrics);
        log.info("[PpoTrainer] 训练完成: round={}, avgLoss={}, policyTableSize={}",
                round, avgLoss, metrics.get("policyTableSize"));
        return metrics;
    }

    /**
     * 保存训练 checkpoint
     *
     * @param path 保存路径（若为空则使用配置默认值）
     */
    public void saveCheckpoint(String path) {
        String savePath = path != null ? path : config.getCheckpointPath();
        try {
            Path dir = Paths.get(savePath);
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
            }

            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String filename = "ppo_checkpoint_" + timestamp + ".json";
            Path filePath = dir.resolve(filename);

            CheckpointData data = new CheckpointData();
            data.setPolicySummary(rlAgent.getPolicySummary());
            data.setConfig(config);
            data.setMetrics(lastMetrics);
            data.setTrainingRound(trainingRound.get());
            data.setTotalSamples(totalSamples.get());

            String json = JSON.toJSONString(data, com.alibaba.fastjson2.JSONWriter.Feature.PrettyFormat);
            Files.writeString(filePath, json);

            log.info("[PpoTrainer] Checkpoint 保存成功: {}", filePath);
        } catch (IOException e) {
            log.error("[PpoTrainer] Checkpoint 保存失败: {}", e.getMessage());
        }
    }

    /**
     * 加载 checkpoint
     *
     * @param path checkpoint 文件路径
     */
    public void loadCheckpoint(String path) {
        try {
            Path filePath = Paths.get(path);
            if (!Files.exists(filePath)) {
                log.warn("[PpoTrainer] Checkpoint 文件不存在: {}", path);
                return;
            }

            String json = Files.readString(filePath);
            CheckpointData data = JSON.parseObject(json, CheckpointData.class);

            if (data != null) {
                trainingRound.set(data.getTrainingRound());
                totalSamples.set(data.getTotalSamples());
                log.info("[PpoTrainer] Checkpoint 加载成功: path={}, round={}, samples={}",
                        path, data.getTrainingRound(), data.getTotalSamples());
            }
        } catch (IOException e) {
            log.error("[PpoTrainer] Checkpoint 加载失败: {}", e.getMessage());
        }
    }

    /**
     * 添加单条经验到缓冲区（实时收集）
     *
     * @param transition 状态转移记录
     */
    public void addExperience(Transition transition) {
        if (transition == null) return;
        experienceBuffer.add(transition);
        totalSamples.incrementAndGet();

        // 若缓冲区超过限制，自动触发清理
        if (experienceBuffer.size() > config.getBatchSize() * 10) {
            trimExperienceBuffer();
        }
    }

    /**
     * 获取经验缓冲区大小
     */
    public int getBufferSize() {
        return experienceBuffer.size();
    }

    /**
     * 获取最近一次训练指标
     */
    public Map<String, Object> getLastMetrics() {
        return Map.copyOf(lastMetrics);
    }

    // ==================== 内部方法 ====================

    /**
     * 计算批次损失（策略损失 + 价值损失）
     */
    private double calculateBatchLoss(List<Transition> batch) {
        double policyLoss = 0.0;
        double valueLoss = 0.0;

        for (Transition t : batch) {
            // 价值损失：MSE
            double value = rlAgent.getValue(t.getState());
            double targetValue = t.getReward() + (t.isDone() ? 0 : config.getGamma() * rlAgent.getValue(t.getNextState()));
            valueLoss += Math.pow(targetValue - value, 2);

            // 策略损失：负对数概率 * 奖励（简化版）
            double logProb = rlAgent.getLogProb(t.getState(), t.getAction());
            policyLoss -= logProb * t.getReward();
        }

        int n = batch.size();
        return (policyLoss / n) + (valueLoss / n);
    }

    /**
     * 裁剪经验缓冲区，保持大小可控
     */
    private void trimExperienceBuffer() {
        int maxSize = config.getMaxPolicyTableSize() * 2;
        if (experienceBuffer.size() > maxSize) {
            int removeCount = experienceBuffer.size() - maxSize;
            // 移除最旧的样本（列表头部）
            for (int i = 0; i < removeCount && !experienceBuffer.isEmpty(); i++) {
                experienceBuffer.remove(0);
            }
            log.debug("[PpoTrainer] 经验缓冲区裁剪: removed={}, currentSize={}", removeCount, experienceBuffer.size());
        }
    }

    // ==================== Checkpoint 数据类 ====================

    @lombok.Data
    public static class CheckpointData {
        private Map<String, Object> policySummary;
        private RlConfig config;
        private Map<String, Object> metrics;
        private int trainingRound;
        private int totalSamples;
    }
}

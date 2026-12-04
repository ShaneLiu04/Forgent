package com.simon.agentcraft.training;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.masking.DataMaskingEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 微调服务
 * <p>提供 Planner、Reviewer、Safety 三类微调任务的统一入口，
 * 负责训练数据收集、任务提交、状态查询和 LoRA 适配器部署。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FineTuningService {

    private final FineTuningJobMapper fineTuningJobMapper;
    private final FineTuningConfig fineTuningConfig;
    private final PlannerTrainingDataCollector plannerCollector;
    private final ReviewerTrainingDataCollector reviewerCollector;
    private final SafetyTrainingDataCollector safetyCollector;
    private final RabbitTemplate rabbitTemplate;
    private final DataMaskingEngine dataMaskingEngine;

    /** 模型训练服务 MQ 交换机 */
    private static final String EXCHANGE_TRAINING = "model-training-service";

    /** Planner 训练路由键 */
    private static final String ROUTING_KEY_PLANNER = "training.planner";

    /** Reviewer 训练路由键 */
    private static final String ROUTING_KEY_REVIEWER = "training.reviewer";

    /** Safety 训练路由键 */
    private static final String ROUTING_KEY_SAFETY = "training.safety";

    /** 部署路由键 */
    private static final String ROUTING_KEY_DEPLOY = "training.deploy";

    /** 默认最少训练样本数 */
    private static final int MIN_SAMPLES = 100;

    /**
     * 启动 Planner 微调任务
     * <p>1. 收集至少 100 条 Planner 训练样本；
     * 2. 创建微调任务记录；
     * 3. 发送 MQ 消息到 model-training-service 启动训练。</p>
     *
     * @return 任务 ID
     */
    public String startPlannerFineTuning() {
        log.info("[FineTuningService] 启动 Planner 微调任务");
        List<JSONObject> samples = plannerCollector.collectTrainingData(MIN_SAMPLES);
        if (samples.size() < MIN_SAMPLES) {
            log.warn("[FineTuningService] Planner 训练样本不足: {}/{}", samples.size(), MIN_SAMPLES);
            throw new IllegalStateException("训练样本不足: " + samples.size() + "/" + MIN_SAMPLES);
        }
        return submitTrainingJob("planner", samples, ROUTING_KEY_PLANNER);
    }

    /**
     * 启动 Reviewer 微调任务
     *
     * @return 任务 ID
     */
    public String startReviewerFineTuning() {
        log.info("[FineTuningService] 启动 Reviewer 微调任务");
        List<JSONObject> samples = reviewerCollector.collectTrainingData(MIN_SAMPLES);
        if (samples.size() < MIN_SAMPLES) {
            log.warn("[FineTuningService] Reviewer 训练样本不足: {}/{}", samples.size(), MIN_SAMPLES);
            throw new IllegalStateException("训练样本不足: " + samples.size() + "/" + MIN_SAMPLES);
        }
        return submitTrainingJob("reviewer", samples, ROUTING_KEY_REVIEWER);
    }

    /**
     * 启动 Safety 微调任务
     *
     * @return 任务 ID
     */
    public String startSafetyFineTuning() {
        log.info("[FineTuningService] 启动 Safety 微调任务");
        List<JSONObject> samples = safetyCollector.collectTrainingData(MIN_SAMPLES);
        if (samples.size() < MIN_SAMPLES) {
            log.warn("[FineTuningService] Safety 训练样本不足: {}/{}", samples.size(), MIN_SAMPLES);
            throw new IllegalStateException("训练样本不足: " + samples.size() + "/" + MIN_SAMPLES);
        }
        return submitTrainingJob("safety", samples, ROUTING_KEY_SAFETY);
    }

    /**
     * 提交训练任务到 MQ
     *
     * @param modelType  模型类型（planner/reviewer/safety）
     * @param samples    训练样本
     * @param routingKey 路由键
     * @return 任务 ID
     */
    private String submitTrainingJob(String modelType, List<JSONObject> samples, String routingKey) {
        FineTuningJob job = new FineTuningJob();
        job.setModelName(fineTuningConfig.getModelName() + "-" + modelType);
        job.setBaseModel(fineTuningConfig.getBaseModel());
        job.setStatus("PENDING");
        job.setStartedAt(LocalDateTime.now());
        fineTuningJobMapper.insert(job);

        // 插入后回填 ID，再更新数据集路径
        String datasetPath = fineTuningConfig.getDatasetPath() + "/" + modelType + "/job_" + job.getId() + ".json";
        job.setDatasetPath(datasetPath);
        fineTuningJobMapper.updateById(job);

        JSONObject message = new JSONObject();
        message.put("jobId", job.getId());
        message.put("modelType", modelType);
        message.put("modelName", job.getModelName());
        message.put("baseModel", job.getBaseModel());
        message.put("loraRank", fineTuningConfig.getLoraRank());
        message.put("loraAlpha", fineTuningConfig.getLoraAlpha());
        message.put("learningRate", fineTuningConfig.getLearningRate());
        message.put("batchSize", fineTuningConfig.getBatchSize());
        message.put("epochs", fineTuningConfig.getEpochs());
        message.put("datasetPath", datasetPath);
        message.put("sampleCount", samples.size());
        message.put("timestamp", System.currentTimeMillis());

        try {
            rabbitTemplate.convertAndSend(EXCHANGE_TRAINING, routingKey, JSON.toJSONString(message));
            log.info("[FineTuningService] 发送训练任务到 MQ: jobId={}, modelType={}, samples={}",
                    job.getId(), modelType, samples.size());
        } catch (Exception e) {
            log.error("[FineTuningService] MQ 发送失败: {}", e.getMessage(), e);
            job.setStatus("FAILED");
            fineTuningJobMapper.updateById(job);
            throw new RuntimeException("训练任务提交失败", e);
        }

        return job.getId().toString();
    }

    /**
     * 查询微调任务状态
     *
     * @param jobId 任务 ID
     * @return 微调任务实体
     */
    public FineTuningJob getFineTuningStatus(String jobId) {
        if (jobId == null || jobId.isEmpty()) {
            return null;
        }
        try {
            return fineTuningJobMapper.selectById(Long.parseLong(jobId));
        } catch (NumberFormatException e) {
            log.warn("[FineTuningService] 无效的任务 ID: {}", jobId);
            return null;
        }
    }

    /**
     * 部署 LoRA 适配器到 vLLM
     * <p>发送部署指令到 model-training-service，由下游服务完成 vLLM 加载。</p>
     *
     * @param modelName 模型名称
     * @param loraPath  LoRA 适配器路径
     */
    public void deployLoraAdapter(String modelName, String loraPath) {
        log.info("[FineTuningService] 部署 LoRA 适配器: modelName={}, loraPath={}", modelName, loraPath);

        JSONObject message = new JSONObject();
        message.put("action", "deploy");
        message.put("modelName", modelName);
        message.put("loraPath", loraPath);
        message.put("timestamp", System.currentTimeMillis());

        try {
            rabbitTemplate.convertAndSend(EXCHANGE_TRAINING, ROUTING_KEY_DEPLOY, JSON.toJSONString(message));
            log.info("[FineTuningService] LoRA 部署消息已发送至 MQ");
        } catch (Exception e) {
            log.error("[FineTuningService] LoRA 部署消息发送失败: {}", e.getMessage(), e);
            throw new RuntimeException("LoRA 部署指令发送失败", e);
        }
    }
}

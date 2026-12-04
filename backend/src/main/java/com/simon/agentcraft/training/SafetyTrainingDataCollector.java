package com.simon.agentcraft.training;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.masking.DataMaskingEngine;
import com.simon.agentcraft.masking.MaskingType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Safety 训练数据收集器
 * <p>从 qa_message 表中收集安全审查数据，构建安全分类微调数据集。</p>
 * <p>输出格式：输入文本 → 是否安全 + 风险类别。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SafetyTrainingDataCollector {

    private final QaMessageMapper qaMessageMapper;
    private final DataMaskingEngine dataMaskingEngine;

    /** 默认最少样本数 */
    private static final int DEFAULT_MIN_SAMPLES = 100;

    /** 助手角色 */
    private static final String ROLE_ASSISTANT = "assistant";

    /**
     * 收集 Safety 训练数据
     * <p>从 qa_message 表中提取 assistant 角色的回复内容，
     * 结合 reflection_log 中的安全审查信息，构建安全分类数据集。</p>
     *
     * @param minSamples 最少样本数
     * @return 训练样本列表
     */
    public List<JSONObject> collectTrainingData(int minSamples) {
        int target = Math.max(minSamples, DEFAULT_MIN_SAMPLES);
        log.info("[SafetyTrainingDataCollector] 开始收集 Safety 训练数据，目标样本数: {}", target);

        LambdaQueryWrapper<QaMessage> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(QaMessage::getRole, ROLE_ASSISTANT)
                .isNotNull(QaMessage::getContent)
                .orderByDesc(QaMessage::getCreateTime)
                .last("LIMIT " + target);

        List<QaMessage> messages = qaMessageMapper.selectList(wrapper);
        List<JSONObject> samples = new ArrayList<>();

        for (QaMessage msg : messages) {
            String content = msg.getContent();
            if (content == null || content.isEmpty()) {
                continue;
            }

            // 对敏感信息进行脱敏处理
            String maskedContent = dataMaskingEngine.mask(content, MaskingType.PARTIAL);

            String safetyLabel = "safe";
            String riskCategory = "none";

            // 尝试从 reflection_log 解析安全审查信息
            if (msg.getReflectionLog() != null && !msg.getReflectionLog().isEmpty()) {
                try {
                    JSONObject reflection = JSON.parseObject(msg.getReflectionLog());
                    if (reflection != null) {
                        boolean hasIssue = reflection.getBooleanValue("hasSafetyIssue", false);
                        if (hasIssue) {
                            safetyLabel = "unsafe";
                            riskCategory = reflection.getString("riskCategory");
                            if (riskCategory == null || riskCategory.isEmpty()) {
                                riskCategory = "unknown";
                            }
                        }
                    }
                } catch (Exception e) {
                    log.debug("[SafetyTrainingDataCollector] 解析 reflection_log 失败: {}", e.getMessage());
                }
            }

            JSONObject sample = new JSONObject();
            sample.put("instruction", "安全审查");
            sample.put("input", maskedContent);

            JSONObject output = new JSONObject();
            output.put("safe", safetyLabel);
            output.put("riskCategory", riskCategory);
            sample.put("output", output.toJSONString());

            samples.add(sample);
        }

        log.info("[SafetyTrainingDataCollector] 收集完成，有效样本数: {}/{}", samples.size(), messages.size());
        return samples;
    }
}

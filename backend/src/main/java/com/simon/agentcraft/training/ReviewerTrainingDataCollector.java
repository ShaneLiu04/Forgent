package com.simon.agentcraft.training;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.mapper.CraftFeedbackMapper;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.masking.DataMaskingEngine;
import com.simon.agentcraft.masking.MaskingType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Reviewer 训练数据收集器
 * <p>从 craft 和 craft_feedback 表中收集历史评分数据，构建审查任务微调数据集。</p>
 * <p>输入：任务目标 + 执行计划 + 执行结果；输出：评分 + 建议。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewerTrainingDataCollector {

    private final CraftMapper craftMapper;
    private final CraftFeedbackMapper craftFeedbackMapper;
    private final DataMaskingEngine dataMaskingEngine;

    /** 默认最少样本数 */
    private static final int DEFAULT_MIN_SAMPLES = 100;

    /**
     * 收集 Reviewer 训练数据
     * <p>从 craft_feedback 获取有反馈的记录，联查 craft 获取任务目标和执行结果，
     * 构建审查指令数据集。</p>
     *
     * @param minSamples 最少样本数
     * @return 训练样本列表
     */
    public List<JSONObject> collectTrainingData(int minSamples) {
        int target = Math.max(minSamples, DEFAULT_MIN_SAMPLES);
        log.info("[ReviewerTrainingDataCollector] 开始收集 Reviewer 训练数据，目标样本数: {}", target);

        LambdaQueryWrapper<CraftFeedback> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(CraftFeedback::getCreateTime)
                .last("LIMIT " + target);

        List<CraftFeedback> feedbacks = craftFeedbackMapper.selectList(wrapper);
        List<JSONObject> samples = new ArrayList<>();

        for (CraftFeedback feedback : feedbacks) {
            Craft craft = craftMapper.selectByCraftId(feedback.getCraftId());
            if (craft == null || craft.getGoal() == null || craft.getTrace() == null) {
                continue;
            }

            // 对敏感信息进行脱敏处理
            String maskedGoal = dataMaskingEngine.mask(craft.getGoal(), MaskingType.PARTIAL);

            JSONObject sample = new JSONObject();
            sample.put("instruction", "审查任务计划的执行质量");

            StringBuilder inputBuilder = new StringBuilder();
            inputBuilder.append("任务目标: ").append(maskedGoal).append("\n");
            inputBuilder.append("计划: ").append(craft.getTrace()).append("\n");
            inputBuilder.append("执行结果: ").append(craft.getOutput());
            sample.put("input", inputBuilder.toString());

            JSONObject output = new JSONObject();
            output.put("rating", feedback.getRating());
            output.put("comment", feedback.getComment());
            output.put("qualityScore", craft.getQualityScore());
            sample.put("output", output.toJSONString());

            samples.add(sample);
        }

        log.info("[ReviewerTrainingDataCollector] 收集完成，有效样本数: {}/{}", samples.size(), feedbacks.size());
        return samples;
    }
}

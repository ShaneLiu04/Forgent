package com.simon.agentcraft.training;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.masking.DataMaskingEngine;
import com.simon.agentcraft.masking.MaskingType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Planner 训练数据收集器
 * <p>从 craft 表中收集高质量完成的任务数据，构建指令微调数据集。</p>
 * <p>输出格式符合 LLaMA-Factory 标准：instruction + input + output。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlannerTrainingDataCollector {

    private final CraftMapper craftMapper;
    private final DataMaskingEngine dataMaskingEngine;

    /** 默认最少样本数 */
    private static final int DEFAULT_MIN_SAMPLES = 100;

    /** 完成状态 */
    private static final String STATUS_COMPLETED = "COMPLETED";

    /** 最低质量评分（craft 表使用 quality_score 作为 reflection_score 的代理） */
    private static final double MIN_QUALITY_SCORE = 0.8;

    /**
     * 收集 Planner 训练数据
     * <p>从 craft 表中筛选状态为 COMPLETED 且质量评分不低于 0.8 的记录，
     * 将任务目标作为输入，执行轨迹（trace）作为输出计划。</p>
     *
     * @param minSamples 最少样本数
     * @return 训练样本列表
     */
    public List<JSONObject> collectTrainingData(int minSamples) {
        int target = Math.max(minSamples, DEFAULT_MIN_SAMPLES);
        log.info("[PlannerTrainingDataCollector] 开始收集 Planner 训练数据，目标样本数: {}", target);

        LambdaQueryWrapper<Craft> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Craft::getStatus, STATUS_COMPLETED)
                .ge(Craft::getQualityScore, MIN_QUALITY_SCORE)
                .isNotNull(Craft::getGoal)
                .isNotNull(Craft::getTrace)
                .orderByDesc(Craft::getCreateTime)
                .last("LIMIT " + target);

        List<Craft> crafts = craftMapper.selectList(wrapper);
        List<JSONObject> samples = new ArrayList<>();

        for (Craft craft : crafts) {
            String goal = craft.getGoal();
            String trace = craft.getTrace();
            if (goal == null || trace == null) {
                continue;
            }

            // 对敏感信息进行脱敏处理
            String maskedGoal = dataMaskingEngine.mask(goal, MaskingType.PARTIAL);

            JSONObject sample = new JSONObject();
            sample.put("instruction", "根据任务目标生成执行计划");
            sample.put("input", maskedGoal);
            sample.put("output", trace);
            samples.add(sample);
        }

        log.info("[PlannerTrainingDataCollector] 收集完成，有效样本数: {}/{}", samples.size(), crafts.size());
        return samples;
    }

    /**
     * 导出训练数据为 LLaMA-Factory 格式的 JSON 文件
     *
     * @param outputPath 输出文件路径
     */
    public void exportToJson(String outputPath) {
        List<JSONObject> samples = collectTrainingData(DEFAULT_MIN_SAMPLES);
        try {
            Files.writeString(Paths.get(outputPath), JSON.toJSONString(samples, com.alibaba.fastjson2.JSONWriter.Feature.PrettyFormat));
            log.info("[PlannerTrainingDataCollector] 训练数据已导出至: {}", outputPath);
        } catch (Exception e) {
            log.error("[PlannerTrainingDataCollector] 导出失败: {}", e.getMessage(), e);
        }
    }
}

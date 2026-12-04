package com.simon.agentcraft.abtest.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.abtest.dto.AbExperimentDTO;
import com.simon.agentcraft.abtest.dto.AbExperimentVariantDTO;
import com.simon.agentcraft.abtest.entity.AbExperiment;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import com.simon.agentcraft.abtest.mapper.AbExperimentEventMapper;
import com.simon.agentcraft.abtest.mapper.AbExperimentMapper;
import com.simon.agentcraft.abtest.mapper.AbExperimentVariantMapper;
import com.simon.agentcraft.abtest.service.AbExperimentService;
import com.simon.agentcraft.abtest.vo.AbExperimentMetricsVO;
import com.simon.agentcraft.abtest.vo.AbExperimentVariantVO;
import com.simon.agentcraft.abtest.vo.AbExperimentVO;
import com.simon.agentcraft.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * A/B 实验管理服务实现
 *
 * <p>设计要点：
 * 1. 创建/更新实验时同步维护 variant，保证事务一致性。
 * 2. variant 权重之和要求等于 100，避免调用方配置错误导致分配偏差。
 * 3. 状态变更只允许单向：draft -> running -> paused/completed，避免异常回退。
 * 4. 指标聚合在 AbExperimentEventMapper 自定义 SQL 中完成，减少内存计算。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AbExperimentServiceImpl implements AbExperimentService {

    private final AbExperimentMapper experimentMapper;
    private final AbExperimentVariantMapper variantMapper;
    private final AbExperimentEventMapper eventMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createExperiment(AbExperimentDTO dto, Long operatorId) {
        validateVariants(dto.getVariants());

        AbExperiment experiment = new AbExperiment();
        experiment.setName(dto.getName());
        experiment.setType(dto.getType());
        experiment.setStatus("draft");
        experiment.setTrafficPercent(dto.getTrafficPercent());
        experiment.setStartTime(dto.getStartTime());
        experiment.setEndTime(dto.getEndTime());
        experiment.setCreatedBy(operatorId);
        experimentMapper.insert(experiment);

        for (AbExperimentVariantDTO v : dto.getVariants()) {
            AbExperimentVariant variant = toVariantEntity(v);
            variant.setExperimentId(experiment.getId());
            variantMapper.insert(variant);
        }

        log.info("[AbExperimentService] 创建实验: id={} name={} type={}", experiment.getId(), experiment.getName(), experiment.getType());
        return experiment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateExperiment(Long id, AbExperimentDTO dto) {
        AbExperiment existing = experimentMapper.selectById(id);
        if (existing == null || existing.getDeleted() != null && existing.getDeleted() == 1) {
            throw new BusinessException("实验不存在");
        }
        if ("completed".equals(existing.getStatus())) {
            throw new BusinessException("已完成的实验不可编辑");
        }

        validateVariants(dto.getVariants());

        existing.setName(dto.getName());
        existing.setType(dto.getType());
        existing.setTrafficPercent(dto.getTrafficPercent());
        existing.setStartTime(dto.getStartTime());
        existing.setEndTime(dto.getEndTime());
        experimentMapper.updateById(existing);

        // 删除旧 variant 并重新写入（简化处理，允许 ID 变化）
        variantMapper.delete(new LambdaQueryWrapper<AbExperimentVariant>()
                .eq(AbExperimentVariant::getExperimentId, id));
        for (AbExperimentVariantDTO v : dto.getVariants()) {
            AbExperimentVariant variant = toVariantEntity(v);
            variant.setExperimentId(id);
            variantMapper.insert(variant);
        }

        log.info("[AbExperimentService] 更新实验: id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteExperiment(Long id) {
        AbExperiment existing = experimentMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("实验不存在");
        }
        experimentMapper.deleteById(id);
        variantMapper.delete(new LambdaQueryWrapper<AbExperimentVariant>()
                .eq(AbExperimentVariant::getExperimentId, id));
        log.info("[AbExperimentService] 删除实验: id={}", id);
    }

    @Override
    public AbExperimentVO getExperiment(Long id) {
        AbExperiment experiment = experimentMapper.selectById(id);
        if (experiment == null || experiment.getDeleted() != null && experiment.getDeleted() == 1) {
            throw new BusinessException("实验不存在");
        }
        return toVO(experiment, loadVariants(id));
    }

    @Override
    public List<AbExperimentVO> listExperiments() {
        List<AbExperiment> experiments = experimentMapper.selectList(
                new LambdaQueryWrapper<AbExperiment>().orderByDesc(AbExperiment::getCreateTime));
        return experiments.stream()
                .map(e -> toVO(e, loadVariants(e.getId())))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startExperiment(Long id) {
        AbExperiment experiment = experimentMapper.selectById(id);
        if (experiment == null) {
            throw new BusinessException("实验不存在");
        }
        if (!"draft".equals(experiment.getStatus()) && !"paused".equals(experiment.getStatus())) {
            throw new BusinessException("只有 draft 或 paused 状态的实验可以启动");
        }
        experiment.setStatus("running");
        if (experiment.getStartTime() == null) {
            experiment.setStartTime(LocalDateTime.now());
        }
        experimentMapper.updateById(experiment);
        log.info("[AbExperimentService] 启动实验: id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pauseExperiment(Long id) {
        AbExperiment experiment = experimentMapper.selectById(id);
        if (experiment == null) {
            throw new BusinessException("实验不存在");
        }
        if (!"running".equals(experiment.getStatus())) {
            throw new BusinessException("只有 running 状态的实验可以暂停");
        }
        experiment.setStatus("paused");
        experimentMapper.updateById(experiment);
        log.info("[AbExperimentService] 暂停实验: id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeExperiment(Long id) {
        AbExperiment experiment = experimentMapper.selectById(id);
        if (experiment == null) {
            throw new BusinessException("实验不存在");
        }
        if (!"running".equals(experiment.getStatus()) && !"paused".equals(experiment.getStatus())) {
            throw new BusinessException("只有 running 或 paused 状态的实验可以完成");
        }
        experiment.setStatus("completed");
        experiment.setEndTime(LocalDateTime.now());
        experimentMapper.updateById(experiment);
        log.info("[AbExperimentService] 完成实验: id={}", id);
    }

    @Override
    public AbExperimentMetricsVO getMetrics(Long experimentId) {
        AbExperiment experiment = experimentMapper.selectById(experimentId);
        if (experiment == null) {
            throw new BusinessException("实验不存在");
        }

        AbExperimentMetricsVO vo = new AbExperimentMetricsVO();
        vo.setExperimentId(experimentId);

        List<Map<String, Object>> aggregates = eventMapper.aggregateByVariant(experimentId);
        Map<Long, Map<String, Object>> latencyMetrics = new HashMap<>();
        for (Map<String, Object> row : aggregates) {
            Long variantId = parseLong(row.get("variantId"));
            String eventType = (String) row.get("eventType");
            Map<String, Object> metrics = latencyMetrics.computeIfAbsent(variantId, k -> new HashMap<>());
            if ("impression".equals(eventType)) {
                metrics.put("impressionCount", row.get("count"));
                metrics.put("avgResponseTimeMs", round(row.get("avgValue")));
                metrics.put("minResponseTimeMs", round(row.get("minValue")));
                metrics.put("maxResponseTimeMs", round(row.get("maxValue")));
            } else if ("fallback".equals(eventType)) {
                metrics.put("fallbackCount", row.get("count"));
            }
        }

        // 计算 fallback 率
        for (Map.Entry<Long, Map<String, Object>> entry : latencyMetrics.entrySet()) {
            long impression = parseLongValue(entry.getValue().getOrDefault("impressionCount", 0L));
            long fallback = parseLongValue(entry.getValue().getOrDefault("fallbackCount", 0L));
            entry.getValue().put("fallbackRate", impression > 0 ? roundDouble((double) fallback / impression) : 0.0);
        }

        // 反馈分布
        List<Map<String, Object>> feedbackRows = eventMapper.aggregateFeedbackByVariant(experimentId);
        Map<Long, Map<String, Object>> feedbackDistribution = new HashMap<>();
        for (Map<String, Object> row : feedbackRows) {
            Long variantId = parseLong(row.get("variantId"));
            double rating = parseDouble(row.get("rating"));
            long count = parseLongValue(row.get("count"));
            Map<String, Object> dist = feedbackDistribution.computeIfAbsent(variantId, k -> {
                Map<String, Object> m = new HashMap<>();
                m.put("positive", 0L);
                m.put("negative", 0L);
                return m;
            });
            if (rating > 0) {
                dist.put("positive", parseLongValue(dist.get("positive")) + count);
            } else {
                dist.put("negative", parseLongValue(dist.get("negative")) + count);
            }
        }
        for (Map<String, Object> dist : feedbackDistribution.values()) {
            long positive = parseLongValue(dist.get("positive"));
            long negative = parseLongValue(dist.get("negative"));
            long total = positive + negative;
            dist.put("total", total);
            dist.put("positiveRate", total > 0 ? roundDouble((double) positive / total) : 0.0);
        }

        vo.setLatencyMetrics(latencyMetrics);
        vo.setFeedbackDistribution(feedbackDistribution);
        return vo;
    }

    private List<AbExperimentVariant> loadVariants(Long experimentId) {
        return variantMapper.selectList(
                new LambdaQueryWrapper<AbExperimentVariant>()
                        .eq(AbExperimentVariant::getExperimentId, experimentId));
    }

    private void validateVariants(List<AbExperimentVariantDTO> variants) {
        if (CollectionUtils.isEmpty(variants)) {
            throw new BusinessException("至少配置一个 variant");
        }
        long totalWeight = variants.stream().mapToInt(AbExperimentVariantDTO::getWeight).sum();
        if (totalWeight != 100) {
            throw new BusinessException("variant 权重之和必须等于 100，当前=" + totalWeight);
        }
    }

    private AbExperimentVariant toVariantEntity(AbExperimentVariantDTO dto) {
        AbExperimentVariant variant = new AbExperimentVariant();
        variant.setName(dto.getName());
        variant.setWeight(dto.getWeight());
        variant.setModelName(dto.getModelName());
        variant.setTemperature(dto.getTemperature());
        variant.setPromptTemplate(dto.getPromptTemplate());
        variant.setRagParamOverrides(dto.getRagParamOverrides());
        variant.setStatus(dto.getStatus());
        return variant;
    }

    private AbExperimentVO toVO(AbExperiment experiment, List<AbExperimentVariant> variants) {
        AbExperimentVO vo = new AbExperimentVO();
        vo.setId(experiment.getId());
        vo.setName(experiment.getName());
        vo.setType(experiment.getType());
        vo.setStatus(experiment.getStatus());
        vo.setTrafficPercent(experiment.getTrafficPercent());
        vo.setStartTime(experiment.getStartTime());
        vo.setEndTime(experiment.getEndTime());
        vo.setCreatedBy(experiment.getCreatedBy());
        vo.setCreateTime(experiment.getCreateTime());
        vo.setUpdateTime(experiment.getUpdateTime());
        vo.setVariants(variants.stream().map(this::toVariantVO).collect(Collectors.toList()));
        return vo;
    }

    private AbExperimentVariantVO toVariantVO(AbExperimentVariant variant) {
        AbExperimentVariantVO vo = new AbExperimentVariantVO();
        vo.setId(variant.getId());
        vo.setExperimentId(variant.getExperimentId());
        vo.setName(variant.getName());
        vo.setWeight(variant.getWeight());
        vo.setModelName(variant.getModelName());
        vo.setTemperature(variant.getTemperature());
        vo.setPromptTemplate(variant.getPromptTemplate());
        vo.setRagParamOverrides(variant.getRagParamOverrides());
        vo.setStatus(variant.getStatus());
        vo.setCreateTime(variant.getCreateTime());
        vo.setUpdateTime(variant.getUpdateTime());
        return vo;
    }

    private Long parseLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private long parseLongValue(Object value) {
        if (value == null) return 0L;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private double parseDouble(Object value) {
        if (value == null) return 0.0;
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private double round(Object value) {
        if (value == null) return 0.0;
        double v = parseDouble(value);
        return Math.round(v * 100.0) / 100.0;
    }

    private double roundDouble(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}

package com.simon.agentcraft.abtest;

import com.simon.agentcraft.abtest.entity.AbExperiment;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import com.simon.agentcraft.abtest.mapper.AbExperimentMapper;
import com.simon.agentcraft.abtest.mapper.AbExperimentVariantMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * A/B 实验分流路由器
 *
 * <p>设计要点：
 * 1. 按 userId 做稳定哈希，保证同一用户在同一实验生命周期内始终进入同一 variant，避免用户体感抖动。
 * 2. 分流步骤：先按 traffic_percent 过滤整体流量，再在实验内部按 variant 权重区间分配。
 * 3. 仅选择状态为 running、在时间窗口内、且存在 active variant 的实验参与分配。
 * 4. 未命中任何实验时返回 null，调用方走默认配置链路。
 * 5. 稳定哈希使用 MurmurHash3 变种，对 userId 字符串的散列均匀性较好。
 */
@Slf4j
@Component
public class ExperimentRouter {

    private final AbExperimentMapper experimentMapper;
    private final AbExperimentVariantMapper variantMapper;

    public ExperimentRouter(AbExperimentMapper experimentMapper,
                            AbExperimentVariantMapper variantMapper) {
        this.experimentMapper = experimentMapper;
        this.variantMapper = variantMapper;
    }

    /**
     * 为用户分配实验 variant
     *
     * @param userId         用户ID（字符串，兼容 Long / UUID / 匿名ID）
     * @param experimentType 实验类型: prompt / model / rag_param
     * @return 命中的 variant；未命中则返回 null
     */
    public AbExperimentVariant assign(String userId, String experimentType) {
        if (userId == null || userId.isBlank()) {
            return null;
        }

        List<AbExperiment> candidates = experimentMapper.selectRunningByType(experimentType);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }

        LocalDateTime now = LocalDateTime.now();
        for (AbExperiment experiment : candidates) {
            if (!isExperimentValid(experiment, now)) {
                continue;
            }

            List<AbExperimentVariant> activeVariants = variantMapper.selectActiveByExperimentId(experiment.getId());
            if (activeVariants == null || activeVariants.isEmpty()) {
                continue;
            }

            // 第一步：按整体流量百分比过滤
            int trafficHash = stableHash(userId + ":" + experiment.getId() + ":traffic");
            if ((trafficHash & 0x7FFFFFFF) % 100 >= experiment.getTrafficPercent()) {
                continue;
            }

            // 第二步：按 variant 权重分配
            return pickVariant(userId, experiment.getId(), activeVariants);
        }

        return null;
    }

    /**
     * 判断实验是否处于可分配状态
     */
    private boolean isExperimentValid(AbExperiment experiment, LocalDateTime now) {
        if (!"running".equals(experiment.getStatus())) {
            return false;
        }
        if (experiment.getStartTime() != null && now.isBefore(experiment.getStartTime())) {
            return false;
        }
        if (experiment.getEndTime() != null && now.isAfter(experiment.getEndTime())) {
            return false;
        }
        return true;
    }

    /**
     * 按权重区间选择 variant，使用稳定哈希
     */
    private AbExperimentVariant pickVariant(String userId, Long experimentId, List<AbExperimentVariant> variants) {
        int totalWeight = variants.stream().mapToInt(AbExperimentVariant::getWeight).sum();
        if (totalWeight <= 0) {
            return null;
        }

        int hash = stableHash(userId + ":" + experimentId + ":variant");
        int bucket = (hash & 0x7FFFFFFF) % totalWeight;

        int cumulative = 0;
        for (AbExperimentVariant variant : variants) {
            cumulative += variant.getWeight();
            if (bucket < cumulative) {
                return variant;
            }
        }

        // 兜底返回最后一个，避免浮点/边界异常
        return variants.get(variants.size() - 1);
    }

    /**
     * 稳定的 32 位哈希（基于 MurmurHash3 思想实现的简化版本）
     */
    int stableHash(String input) {
        byte[] data = input.getBytes(StandardCharsets.UTF_8);
        int seed = 0x9747b28c;
        int c1 = 0xcc9e2d51;
        int c2 = 0x1b873593;
        int length = data.length;
        int h1 = seed;
        int roundedEnd = (length & 0xfffffffc);

        for (int i = 0; i < roundedEnd; i += 4) {
            int k1 = (data[i] & 0xff)
                    | ((data[i + 1] & 0xff) << 8)
                    | ((data[i + 2] & 0xff) << 16)
                    | (data[i + 3] << 24);

            k1 *= c1;
            k1 = Integer.rotateLeft(k1, 15);
            k1 *= c2;

            h1 ^= k1;
            h1 = Integer.rotateLeft(h1, 13);
            h1 = h1 * 5 + 0xe6546b64;
        }

        int k1 = 0;
        switch (length & 0x03) {
            case 3:
                k1 = (data[roundedEnd + 2] & 0xff) << 16;
                // fall through
            case 2:
                k1 |= (data[roundedEnd + 1] & 0xff) << 8;
                // fall through
            case 1:
                k1 |= data[roundedEnd] & 0xff;
                k1 *= c1;
                k1 = Integer.rotateLeft(k1, 15);
                k1 *= c2;
                h1 ^= k1;
            default:
                // do nothing
        }

        h1 ^= length;
        h1 ^= h1 >>> 16;
        h1 *= 0x85ebca6b;
        h1 ^= h1 >>> 13;
        h1 *= 0xc2b2ae35;
        h1 ^= h1 >>> 16;

        return h1;
    }
}

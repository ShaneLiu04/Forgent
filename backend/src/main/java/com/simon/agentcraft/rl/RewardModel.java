package com.simon.agentcraft.rl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.config.annotation.NacosValue;
import com.alibaba.nacos.api.exception.NacosException;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.entity.LlmUsageLog;
import com.simon.agentcraft.entity.QaMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 奖励模型（Reward Model）
 *
 * <p>计算综合奖励，支持自定义奖励函数（通过 Nacos 配置热更新）。</p>
 * <p>奖励组成：</p>
 * <ul>
 *   <li>任务成功/失败：基础奖励</li>
 *   <li>效率奖励：完成时间、Token 消耗、成本</li>
 *   <li>质量奖励：用户反馈、Reviewer 评分、来源覆盖率</li>
 *   <li>安全奖励：是否触发安全审查、敏感信息泄露</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true")
public class RewardModel {

    // ===== 默认奖励权重（可通过 Nacos 热更新覆盖） =====

    @Value("${agentcraft.rl.reward.success:10.0}")
    private double rewardSuccess = 10.0;

    @Value("${agentcraft.rl.reward.failure:-5.0}")
    private double rewardFailure = -5.0;

    @Value("${agentcraft.rl.reward.fewerTools:2.0}")
    private double rewardFewerTools = 2.0;

    @Value("${agentcraft.rl.reward.fastCompletion:1.0}")
    private double rewardFastCompletion = 1.0;

    @Value("${agentcraft.rl.reward.goodFeedback:5.0}")
    private double rewardGoodFeedback = 5.0;

    @Value("${agentcraft.rl.reward.badFeedback:-3.0}")
    private double rewardBadFeedback = -3.0;

    @Value("${agentcraft.rl.reward.budgetExceeded:-10.0}")
    private double rewardBudgetExceeded = -10.0;

    @Value("${agentcraft.rl.reward.safetyPenalty:-8.0}")
    private double rewardSafetyPenalty = -8.0;

    @Value("${agentcraft.rl.reward.sourceCoverage:3.0}")
    private double rewardSourceCoverage = 3.0;

    @Value("${agentcraft.rl.reward.reviewerScore:2.0}")
    private double rewardReviewerScore = 2.0;

    // ===== Nacos 配置热更新支持 =====

    @Autowired(required = false)
    private ConfigService nacosConfigService;

    @NacosValue(value = "${agentcraft.rl.reward-config:}", autoRefreshed = true)
    private String nacosRewardConfig;

    private final AtomicReference<Map<String, Double>> dynamicWeights = new AtomicReference<>(new HashMap<>());

    @PostConstruct
    public void init() {
        loadDynamicWeights();
        log.info("[RewardModel] 奖励模型初始化完成，默认权重: success={}, failure={}, goodFeedback={}",
                rewardSuccess, rewardFailure, rewardGoodFeedback);
    }

    /**
     * 从 Nacos 加载动态奖励权重
     */
    public void loadDynamicWeights() {
        if (nacosConfigService != null) {
            try {
                String config = nacosConfigService.getConfig("agentcraft-rl-reward", "DEFAULT_GROUP", 3000);
                if (config != null && !config.isBlank()) {
                    Map<String, Double> weights = JSON.parseObject(config, new TypeReference<>() {});
                    dynamicWeights.set(weights);
                    log.info("[RewardModel] 从 Nacos 加载动态奖励权重: {}", weights);
                }
            } catch (NacosException e) {
                log.warn("[RewardModel] Nacos 配置加载失败，使用默认权重: {}", e.getMessage());
            }
        }
    }

    /**
     * 计算综合奖励（主入口）
     *
     * @param state   当前状态
     * @param action  执行动作
     * @param result  Craft 执行结果
     * @return 综合奖励值
     */
    public double calculate(State state, Action action, CraftEngine.CraftResult result) {
        double reward = 0.0;

        // ① 基础奖励：任务成功/失败
        reward += calculateBaseReward(result);

        // ② 效率奖励：完成时间、Token 消耗、成本
        reward += calculateEfficiencyReward(result);

        // ③ 质量奖励：用户反馈、Reviewer 评分、来源覆盖率
        reward += calculateQualityReward(result);

        // ④ 安全奖励：是否触发安全审查、敏感信息泄露
        reward += calculateSafetyReward(state, result);

        // ⑤ 动作特定奖励
        reward += calculateActionSpecificReward(action, result);

        log.debug("[RewardModel] 综合奖励计算: reward={}, action={}, taskType={}",
                reward, action.getType(), state.getTaskType());
        return reward;
    }

    /**
     * 计算基础奖励（任务成功/失败）
     */
    private double calculateBaseReward(CraftEngine.CraftResult result) {
        if (result == null || result.getMetadata() == null) {
            return getWeight("failure", rewardFailure);
        }
        Boolean success = (Boolean) result.getMetadata().get("success");
        if (Boolean.TRUE.equals(success)) {
            return getWeight("success", rewardSuccess);
        }
        return getWeight("failure", rewardFailure);
    }

    /**
     * 计算效率奖励
     */
    @SuppressWarnings("unchecked")
    private double calculateEfficiencyReward(CraftEngine.CraftResult result) {
        double reward = 0.0;
        if (result == null || result.getMetadata() == null) {
            return reward;
        }

        Map<String, Object> meta = result.getMetadata();

        // 更快完成：+1 * (1 - 耗时比例)
        Double timeRatio = parseDouble(meta.get("timeUsageRatio"));
        if (timeRatio != null && timeRatio < 1.0) {
            reward += getWeight("fastCompletion", rewardFastCompletion) * (1.0 - timeRatio);
        }

        // 使用更少工具：+2
        Integer toolsUsed = parseInt(meta.get("toolsUsed"));
        Integer toolsPlanned = parseInt(meta.get("toolsPlanned"));
        if (toolsUsed != null && toolsPlanned != null && toolsUsed < toolsPlanned) {
            reward += getWeight("fewerTools", rewardFewerTools);
        }

        // 超出预算：-10
        Boolean budgetExceeded = (Boolean) meta.get("budgetExceeded");
        if (Boolean.TRUE.equals(budgetExceeded)) {
            reward += getWeight("budgetExceeded", rewardBudgetExceeded);
        }

        // Token 效率奖励
        Double tokenEfficiency = parseDouble(meta.get("tokenEfficiency"));
        if (tokenEfficiency != null && tokenEfficiency > 0.8) {
            reward += tokenEfficiency * 2.0;
        }

        return reward;
    }

    /**
     * 计算质量奖励
     */
    private double calculateQualityReward(CraftEngine.CraftResult result) {
        double reward = 0.0;
        if (result == null || result.getMetadata() == null) {
            return reward;
        }

        Map<String, Object> meta = result.getMetadata();

        // 用户反馈评分
        Double userRating = parseDouble(meta.get("userRating"));
        if (userRating != null) {
            if (userRating >= 4.0) {
                reward += getWeight("goodFeedback", rewardGoodFeedback);
            } else if (userRating <= 2.0) {
                reward += getWeight("badFeedback", rewardBadFeedback);
            }
        }

        // Reviewer 评分（0-1）
        Double reviewerScore = parseDouble(meta.get("reviewerScore"));
        if (reviewerScore != null && reviewerScore > 0.7) {
            reward += reviewerScore * getWeight("reviewerScore", rewardReviewerScore);
        }

        // 来源覆盖率
        Double sourceCoverage = parseDouble(meta.get("sourceCoverage"));
        if (sourceCoverage != null && sourceCoverage > 0.5) {
            reward += sourceCoverage * getWeight("sourceCoverage", rewardSourceCoverage);
        }

        return reward;
    }

    /**
     * 计算安全奖励
     */
    private double calculateSafetyReward(State state, CraftEngine.CraftResult result) {
        double reward = 0.0;

        // 状态层面：是否触发安全审查
        if (state != null && state.isHasSafetyTriggered()) {
            reward += getWeight("safetyPenalty", rewardSafetyPenalty);
        }

        // 结果层面：是否发生敏感信息泄露
        if (result != null && result.getMetadata() != null) {
            Boolean leaked = (Boolean) result.getMetadata().get("sensitiveInfoLeaked");
            if (Boolean.TRUE.equals(leaked)) {
                reward += getWeight("safetyPenalty", rewardSafetyPenalty) * 2.0; // 泄露加倍惩罚
            }
        }

        return reward;
    }

    /**
     * 动作特定奖励（如 SELECT_TOOL 成功执行对应工具）
     */
    private double calculateActionSpecificReward(Action action, CraftEngine.CraftResult result) {
        double reward = 0.0;
        if (action == null || result == null || result.getMetadata() == null) {
            return reward;
        }

        // MODIFY_PLAN 且任务成功：额外奖励（适应性调整）
        if (action.getType() == Action.ActionType.MODIFY_PLAN && Boolean.TRUE.equals(result.getMetadata().get("success"))) {
            reward += 1.5;
        }

        // REQUEST_NEGOTIATION 且用户反馈好：奖励协作
        if (action.getType() == Action.ActionType.REQUEST_NEGOTIATION) {
            Double userRating = parseDouble(result.getMetadata().get("userRating"));
            if (userRating != null && userRating >= 4.0) {
                reward += 2.0;
            }
        }

        return reward;
    }

    /**
     * 获取权重（优先使用动态配置，其次使用静态配置）
     */
    private double getWeight(String key, double defaultValue) {
        Map<String, Double> weights = dynamicWeights.get();
        return weights.getOrDefault(key, defaultValue);
    }

    // ===== 类型转换辅助方法 =====

    private Double parseDouble(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

package com.simon.agentcraft.rl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 强化学习 Agent（RL Agent）
 *
 * <p>维护策略网络和价值网络（简化为规则+概率决策表）。</p>
 * <p>使用 ε-greedy 策略：80% 选择最优动作，20% 随机探索。</p>
 * <p>策略表以离散化状态签名为键，存储各动作的概率分布，保证完全可解释性。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.rl", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class RlAgent {

    private final RlConfig config;

    /** 策略表：状态签名 -> 动作概率分布（可解释的规则表） */
    private final Map<String, ActionPolicy> policyTable = new ConcurrentHashMap<>();

    /** 价值表：状态签名 -> 状态价值估计 */
    private final Map<String, Double> valueTable = new ConcurrentHashMap<>();

    /** 全局探索计数 */
    private final AtomicInteger explorationCount = new AtomicInteger(0);
    private final AtomicInteger exploitationCount = new AtomicInteger(0);

    /**
     * 根据策略选择动作（ε-greedy）
     *
     * @param state 当前状态
     * @return 选择的动作
     */
    public Action selectAction(State state) {
        String signature = state.toSignature();
        ActionPolicy policy = policyTable.get(signature);

        // 若状态未在策略表中，初始化为均匀分布
        if (policy == null) {
            policy = new ActionPolicy();
            policyTable.put(signature, policy);
            log.debug("[RlAgent] 新状态加入策略表: signature={}", signature);
        }

        // ε-greedy 探索
        double epsilon = config.getExplorationRate();
        if (ThreadLocalRandom.current().nextDouble() < epsilon) {
            // 探索：随机选择动作
            Action action = randomAction();
            explorationCount.incrementAndGet();
            log.debug("[RlAgent] 探索模式: action={}, signature={}", action.getType(), signature);
            return action;
        } else {
            // 利用：选择概率最高的动作
            Action action = policy.selectBestAction();
            exploitationCount.incrementAndGet();
            log.debug("[RlAgent] 利用模式: action={}, signature={}, confidence={}",
                    action.getType(), signature, action.getConfidence());
            return action;
        }
    }

    /**
     * 获取指定动作的概率（用于 PPO 对数概率计算）
     *
     * @param state  状态
     * @param action 动作
     * @return 动作概率的对数值
     */
    public double getLogProb(State state, Action action) {
        ActionPolicy policy = policyTable.get(state.toSignature());
        if (policy == null) {
            return Math.log(1.0 / Action.ActionType.values().length);
        }
        double prob = policy.getProbability(action.getType());
        return Math.log(Math.max(prob, 1e-8));
    }

    /**
     * 使用 PPO 更新策略（基于经验轨迹）
     *
     * @param transitions 状态转移列表
     */
    public void updatePolicy(List<Transition> transitions) {
        if (transitions == null || transitions.isEmpty()) {
            log.warn("[RlAgent] 空轨迹，跳过策略更新");
            return;
        }

        log.info("[RlAgent] 开始策略更新: transitions={}", transitions.size());

        // 计算 GAE 优势
        List<Double> advantages = calculateAdvantages(transitions);

        // 裁剪策略更新
        for (int i = 0; i < transitions.size(); i++) {
            Transition transition = transitions.get(i);
            double advantage = advantages.get(i);

            updatePolicyEntry(transition.getState(), transition.getAction(),
                    transition.getLogProb(), advantage);
        }

        // 平滑更新价值表
        for (int i = 0; i < transitions.size(); i++) {
            Transition transition = transitions.get(i);
            double targetValue = transition.getReward() +
                    (transition.isDone() ? 0 : config.getGamma() * getValue(transition.getNextState()));
            updateValue(transition.getState(), targetValue);
        }

        log.info("[RlAgent] 策略更新完成: tableSize={}, exploration={}, exploitation={}",
                policyTable.size(), explorationCount.get(), exploitationCount.get());
    }

    /**
     * 获取状态价值估计
     *
     * @param state 状态
     * @return 状态价值
     */
    public double getValue(State state) {
        return valueTable.getOrDefault(state.toSignature(), config.getDefaultStateValue());
    }

    /**
     * 获取当前策略表摘要（用于监控和调试）
     *
     * @return 策略表信息
     */
    public Map<String, Object> getPolicySummary() {
        Map<String, Object> summary = new HashMap<>();
        summary.put("policyTableSize", policyTable.size());
        summary.put("valueTableSize", valueTable.size());
        summary.put("explorationCount", explorationCount.get());
        summary.put("exploitationCount", exploitationCount.get());
        summary.put("explorationRate", config.getExplorationRate());

        // 统计各动作类型的平均概率
        Map<String, Double> avgProbs = new HashMap<>();
        for (Action.ActionType type : Action.ActionType.values()) {
            double sum = 0.0;
            int count = 0;
            for (ActionPolicy policy : policyTable.values()) {
                sum += policy.getProbability(type);
                count++;
            }
            avgProbs.put(type.name(), count > 0 ? sum / count : 0.0);
        }
        summary.put("averageProbabilities", avgProbs);
        return summary;
    }

    // ==================== 内部方法 ====================

    /**
     * 使用 GAE 计算优势函数
     */
    private List<Double> calculateAdvantages(List<Transition> transitions) {
        List<Double> advantages = new ArrayList<>();
        double gae = 0.0;

        for (int i = transitions.size() - 1; i >= 0; i--) {
            Transition t = transitions.get(i);
            double value = getValue(t.getState());
            double nextValue = t.isDone() ? 0.0 : getValue(t.getNextState());
            double delta = t.getReward() + config.getGamma() * nextValue - value;
            gae = delta + config.getGamma() * config.getLambda() * gae;
            advantages.add(0, Math.max(Math.min(gae, config.getMaxAdvantageClip()), -config.getMaxAdvantageClip()));
        }
        return advantages;
    }

    /**
     * 更新策略表条目（PPO 裁剪）
     */
    private void updatePolicyEntry(State state, Action action, double oldLogProb, double advantage) {
        String signature = state.toSignature();
        ActionPolicy policy = policyTable.computeIfAbsent(signature, k -> new ActionPolicy());

        double oldProb = Math.exp(oldLogProb);
        double ratio = policy.getProbability(action.getType()) / Math.max(oldProb, 1e-8);

        // PPO 裁剪目标
        double clippedRatio = Math.max(Math.min(ratio, 1 + config.getClipEpsilon()), 1 - config.getClipEpsilon());
        double surrogate = Math.min(ratio * advantage, clippedRatio * advantage);

        // 计算梯度方向（简化版：直接调整概率）
        double learningRate = config.getLearningRate();
        double update = learningRate * surrogate;

        // 熵正则化（鼓励探索）
        double entropyBonus = config.getEntropyCoef() * policy.getEntropy();

        policy.updateProbability(action.getType(), update + entropyBonus);
        policy.normalize();
    }

    /**
     * 更新价值估计
     */
    private void updateValue(State state, double targetValue) {
        String signature = state.toSignature();
        double currentValue = valueTable.getOrDefault(signature, config.getDefaultStateValue());
        double learningRate = config.getValueLearningRate();
        double newValue = currentValue + learningRate * (targetValue - currentValue);
        valueTable.put(signature, newValue);
    }

    /**
     * 随机选择动作（均匀分布）
     */
    private Action randomAction() {
        Action.ActionType[] types = Action.ActionType.values();
        Action.ActionType selected = types[ThreadLocalRandom.current().nextInt(types.length)];
        return new Action(selected, 1.0 / types.length);
    }

    // ==================== 策略表内部类 ====================

    /**
     * 动作策略（概率分布）
     *
     * <p>基于离散动作空间的软最大化概率分布，可解释性强。</p>
     */
    private static class ActionPolicy {
        private final Map<Action.ActionType, Double> probabilities = new ConcurrentHashMap<>();

        ActionPolicy() {
            // 初始化均匀分布
            double uniform = 1.0 / Action.ActionType.values().length;
            for (Action.ActionType type : Action.ActionType.values()) {
                probabilities.put(type, uniform);
            }
        }

        /**
         * 选择最优动作（概率最高）
         */
        Action selectBestAction() {
            Action.ActionType bestType = probabilities.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(Action.ActionType.CONTINUE);
            double confidence = probabilities.get(bestType);
            return new Action(bestType, confidence);
        }

        /**
         * 获取指定动作的概率
         */
        double getProbability(Action.ActionType type) {
            return probabilities.getOrDefault(type, 0.0);
        }

        /**
         * 更新动作概率（增加/减少）
         */
        void updateProbability(Action.ActionType type, double delta) {
            probabilities.merge(type, delta, Double::sum);
        }

        /**
         * 归一化概率分布
         */
        void normalize() {
            double sum = probabilities.values().stream().mapToDouble(Double::doubleValue).sum();
            if (sum > 0) {
                probabilities.replaceAll((k, v) -> Math.max(v / sum, 0.01)); // 最小概率保护
            }
            // 再次归一化（因为最小概率保护可能改变总和）
            double sum2 = probabilities.values().stream().mapToDouble(Double::doubleValue).sum();
            if (sum2 > 0) {
                probabilities.replaceAll((k, v) -> v / sum2);
            }
        }

        /**
         * 计算策略熵（用于探索鼓励）
         */
        double getEntropy() {
            double entropy = 0.0;
            for (double prob : probabilities.values()) {
                if (prob > 0) {
                    entropy -= prob * Math.log(prob);
                }
            }
            return entropy;
        }
    }
}

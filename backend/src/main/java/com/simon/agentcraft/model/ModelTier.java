package com.simon.agentcraft.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模型分层等级枚举
 *
 * <p>根据模型参数量与推理能力划分三个层级，用于分层模型策略：</p>
 * <ul>
 *   <li><b>TIER_1</b>：轻量模型（1B-3B），适用于简单对话、快速查询、单轮问答</li>
 *   <li><b>TIER_2</b>：标准模型（7B-14B），适用于常规任务、多轮对话、标准RAG</li>
 *   <li><b>TIER_3</b>：大模型（14B+），适用于复杂推理、代码生成、深度分析、多工具协作</li>
 * </ul>
 */
@Getter
@RequiredArgsConstructor
public enum ModelTier {

    /** 轻量模型：1B-3B，适用于简单对话与快速查询 */
    TIER_1("轻量模型", "1B-3B", 1),

    /** 标准模型：7B-14B，适用于常规任务与标准RAG */
    TIER_2("标准模型", "7B-14B", 2),

    /** 大模型：14B+，适用于复杂推理与深度分析 */
    TIER_3("大模型", "14B+", 3);

    private final String displayName;
    private final String parameterRange;
    private final int priority;

    /**
     * 获取下一个更低层级（降级方向）
     */
    public ModelTier nextLowerTier() {
        return switch (this) {
            case TIER_3 -> TIER_2;
            case TIER_2 -> TIER_1;
            case TIER_1 -> null;
        };
    }

    /**
     * 根据优先级数字获取枚举
     */
    public static ModelTier fromPriority(int priority) {
        for (ModelTier tier : values()) {
            if (tier.priority == priority) {
                return tier;
            }
        }
        return TIER_2;
    }
}

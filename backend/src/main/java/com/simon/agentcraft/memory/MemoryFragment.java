package com.simon.agentcraft.memory;

import java.time.LocalDateTime;

/**
 * 统一记忆片段，用于多路召回后的融合排序。
 *
 * @param id        记忆唯一标识
 * @param scope     记忆层级
 * @param text      记忆文本内容
 * @param score     综合相关性分数
 * @param keywordScore 关键词命中分数
 * @param vectorScore  向量相似度分数
 * @param weight    类型权重/置信度
 * @param createdAt 创建时间
 */
public record MemoryFragment(
        String id,
        SharedMemoryBus.MemoryScope scope,
        String text,
        double score,
        double keywordScore,
        double vectorScore,
        double weight,
        LocalDateTime createdAt
) {

    /**
     * 使用单一分数创建片段。
     */
    public static MemoryFragment of(String id, SharedMemoryBus.MemoryScope scope,
                                     String text, double score, double weight) {
        return new MemoryFragment(id, scope, text, score, score, 0.0, weight, null);
    }

    /**
     * 使用关键词与向量双分数创建片段。
     */
    public static MemoryFragment of(String id, SharedMemoryBus.MemoryScope scope,
                                     String text, double keywordScore,
                                     double vectorScore, double weight) {
        // 综合分数：关键词 40% + 向量 60%，再乘以类型权重
        double combined = (keywordScore * 0.4 + vectorScore * 0.6) * weight;
        return new MemoryFragment(id, scope, text, combined, keywordScore, vectorScore, weight, null);
    }
}

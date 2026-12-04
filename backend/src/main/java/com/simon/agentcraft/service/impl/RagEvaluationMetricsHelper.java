package com.simon.agentcraft.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * RAG 评测指标计算辅助类
 *
 * <p>封装 Recall@K、MRR、Context Precision 等无状态计算逻辑，便于单元测试。</p>
 */
class RagEvaluationMetricsHelper {

    private RagEvaluationMetricsHelper() {
    }

    /**
     * 计算 Recall@K
     *
     * @param retrievedIds 召回切片 ID 列表（按相关性降序）
     * @param expectedIds  期望命中的切片 ID 列表
     * @param k            Top-K
     * @return 召回率，范围 [0, 1]
     */
    static double computeRecallAtK(List<String> retrievedIds, List<String> expectedIds, int k) {
        if (expectedIds == null || expectedIds.isEmpty()) {
            return 0.0;
        }
        Set<String> expectedSet = new HashSet<>(expectedIds);
        int topK = Math.min(k, retrievedIds == null ? 0 : retrievedIds.size());
        int hit = 0;
        for (int i = 0; i < topK; i++) {
            if (expectedSet.contains(retrievedIds.get(i))) {
                hit++;
            }
        }
        return (double) hit / expectedSet.size();
    }

    /**
     * 计算 MRR（Mean Reciprocal Rank）
     *
     * @param retrievedIds 召回切片 ID 列表（按相关性降序）
     * @param expectedIds  期望命中的切片 ID 列表
     * @return MRR，范围 [0, 1]
     */
    static double computeMrr(List<String> retrievedIds, List<String> expectedIds) {
        if (expectedIds == null || expectedIds.isEmpty() || retrievedIds == null || retrievedIds.isEmpty()) {
            return 0.0;
        }
        Set<String> expectedSet = new HashSet<>(expectedIds);
        for (int i = 0; i < retrievedIds.size(); i++) {
            if (expectedSet.contains(retrievedIds.get(i))) {
                return 1.0 / (i + 1);
            }
        }
        return 0.0;
    }

    /**
     * 计算上下文精确率（Average Precision）
     *
     * <p>AP = (1 / R) * Σ P(i) * rel(i)，R 为期望切片数。</p>
     *
     * @param retrievedIds 召回切片 ID 列表（按相关性降序）
     * @param expectedIds  期望命中的切片 ID 列表
     * @return 平均精确率，范围 [0, 1]
     */
    static double computeContextPrecision(List<String> retrievedIds, List<String> expectedIds) {
        if (expectedIds == null || expectedIds.isEmpty() || retrievedIds == null || retrievedIds.isEmpty()) {
            return 0.0;
        }
        Set<String> expectedSet = new HashSet<>(expectedIds);
        int relevantCount = 0;
        double precisionSum = 0.0;
        for (int i = 0; i < retrievedIds.size(); i++) {
            if (expectedSet.contains(retrievedIds.get(i))) {
                relevantCount++;
                precisionSum += (double) relevantCount / (i + 1);
            }
        }
        if (relevantCount == 0) {
            return 0.0;
        }
        return precisionSum / expectedSet.size();
    }

    /**
     * 从 LLM 评分输出中解析整数分数
     *
     * <p>优先提取输出中的第一个整数，若解析失败则返回 null。</p>
     */
    static Integer parseJudgeScore(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        // 优先匹配纯数字或文本中的第一个整数
        String trimmed = text.trim();
        if (trimmed.matches("\\d+")) {
            try {
                return Integer.parseInt(trimmed);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d+").matcher(trimmed);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}

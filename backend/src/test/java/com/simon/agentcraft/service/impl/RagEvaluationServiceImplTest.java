package com.simon.agentcraft.service.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RagEvaluationServiceImpl 单元测试
 *
 * <p>覆盖 RAG 评测核心指标计算逻辑，不依赖 Spring 容器。</p>
 */
class RagEvaluationServiceImplTest {

    @Test
    @DisplayName("Recall@K 应正确计算期望切片在 Top-K 中的命中比例")
    void computeRecallAtK() {
        List<String> retrieved = List.of("a", "b", "c", "d", "e", "f");
        List<String> expected = List.of("b", "d", "z");

        assertThat(RagEvaluationMetricsHelper.computeRecallAtK(retrieved, expected, 1))
                .isEqualTo(0.0);
        assertThat(RagEvaluationMetricsHelper.computeRecallAtK(retrieved, expected, 3))
                .isEqualTo(1.0 / 3.0);
        assertThat(RagEvaluationMetricsHelper.computeRecallAtK(retrieved, expected, 5))
                .isEqualTo(2.0 / 3.0);
        assertThat(RagEvaluationMetricsHelper.computeRecallAtK(retrieved, expected, 100))
                .isEqualTo(2.0 / 3.0);
    }

    @Test
    @DisplayName("当期望列表为空时，Recall@K 返回 0")
    void recallAtKWithEmptyExpected() {
        List<String> retrieved = List.of("a", "b");
        assertThat(RagEvaluationMetricsHelper.computeRecallAtK(retrieved, List.of(), 5))
                .isEqualTo(0.0);
    }

    @Test
    @DisplayName("MRR 应返回首个相关切片的倒数排名")
    void computeMrr() {
        List<String> retrieved = List.of("a", "b", "c", "d");
        List<String> expectedFirstAt2 = List.of("b", "z");
        assertThat(RagEvaluationMetricsHelper.computeMrr(retrieved, expectedFirstAt2))
                .isEqualTo(0.5);

        List<String> expectedFirstAt1 = List.of("a");
        assertThat(RagEvaluationMetricsHelper.computeMrr(retrieved, expectedFirstAt1))
                .isEqualTo(1.0);

        List<String> expectedNone = List.of("z");
        assertThat(RagEvaluationMetricsHelper.computeMrr(retrieved, expectedNone))
                .isEqualTo(0.0);
    }

    @Test
    @DisplayName("Context Precision 应按 Average Precision 公式计算")
    void computeContextPrecision() {
        // 期望：a, c；召回顺序：a(1), b(2), c(3), d(4)
        // AP = (1/1 + 2/3) / 2 = (1 + 0.666...) / 2 = 0.8333...
        List<String> retrieved = List.of("a", "b", "c", "d");
        List<String> expected = List.of("a", "c");
        assertThat(RagEvaluationMetricsHelper.computeContextPrecision(retrieved, expected))
                .isEqualTo((1.0 + 2.0 / 3.0) / 2.0);
    }

    @Test
    @DisplayName("当没有召回相关切片时，Context Precision 返回 0")
    void contextPrecisionWithNoRelevant() {
        List<String> retrieved = List.of("a", "b");
        List<String> expected = List.of("z");
        assertThat(RagEvaluationMetricsHelper.computeContextPrecision(retrieved, expected))
                .isEqualTo(0.0);
    }

    @Test
    @DisplayName("LLM 评分输出解析应提取整数分数")
    void parseJudgeScore() {
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("5")).isEqualTo(5);
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("3")).isEqualTo(3);
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("评分：4分")).isEqualTo(4);
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("  2  ")).isEqualTo(2);
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("无效")).isNull();
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore("")).isNull();
        assertThat(RagEvaluationMetricsHelper.parseJudgeScore(null)).isNull();
    }
}

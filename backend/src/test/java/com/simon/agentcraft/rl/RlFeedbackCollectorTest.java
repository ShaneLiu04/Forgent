package com.simon.agentcraft.rl;

import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.entity.LlmUsageLog;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.CraftFeedbackMapper;
import com.simon.agentcraft.mapper.LlmUsageLogMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.metrics.MetricsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * RlFeedbackCollector 单元测试
 *
 * <p>测试从多个数据源收集反馈数据。</p>
 */
class RlFeedbackCollectorTest {

    private CraftFeedbackMapper craftFeedbackMapper;
    private QaMessageMapper qaMessageMapper;
    private LlmUsageLogMapper llmUsageLogMapper;
    private MetricsService metricsService;
    private RlFeedbackCollector collector;

    @BeforeEach
    void setUp() {
        craftFeedbackMapper = mock(CraftFeedbackMapper.class);
        qaMessageMapper = mock(QaMessageMapper.class);
        llmUsageLogMapper = mock(LlmUsageLogMapper.class);
        metricsService = mock(MetricsService.class);
        collector = new RlFeedbackCollector(
                craftFeedbackMapper, qaMessageMapper, llmUsageLogMapper, metricsService
        );
    }

    @Test
    void shouldCollectFeedbackFromAllSources() {
        String craftId = "test-craft-001";
        mockFeedbackData();

        Map<String, Object> feedback = collector.collectEpisodeFeedback(craftId);

        assertThat(feedback).isNotEmpty();
        assertThat(feedback).containsKeys("userRating", "hasExplicitFeedback", "isFallback",
                "sourceCoverage", "totalCost", "totalTokens", "metricsRecorded");
    }

    @Test
    void shouldHandleEmptyFeedback() {
        String craftId = "test-craft-002";
        when(craftFeedbackMapper.selectList(any())).thenReturn(List.of());
        when(qaMessageMapper.selectList(any())).thenReturn(List.of());
        when(llmUsageLogMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> feedback = collector.collectEpisodeFeedback(craftId);

        assertThat(feedback).isNotEmpty();
        assertThat(feedback.get("userRating")).isEqualTo(0.0);
        assertThat(feedback.get("isFallback")).isEqualTo(false);
        assertThat(feedback.get("totalCost")).isEqualTo(0.0);
    }

    @Test
    void shouldCalculateAverageUserRating() {
        CraftFeedback fb1 = new CraftFeedback();
        fb1.setRating(5);
        CraftFeedback fb2 = new CraftFeedback();
        fb2.setRating(3);
        when(craftFeedbackMapper.selectList(any())).thenReturn(List.of(fb1, fb2));
        when(qaMessageMapper.selectList(any())).thenReturn(List.of());
        when(llmUsageLogMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> feedback = collector.collectEpisodeFeedback("test");

        assertThat(feedback.get("userRating")).isEqualTo(4.0);
        assertThat(feedback.get("feedbackCount")).isEqualTo(2);
    }

    @Test
    void shouldCalculateAnswerQualityMetrics() {
        QaMessage msg1 = new QaMessage();
        msg1.setIsFallback(0);
        msg1.setSources("[{}]");
        msg1.setTokensUsed(100);
        msg1.setResponseTime(500);
        msg1.setFeedback(1);

        QaMessage msg2 = new QaMessage();
        msg2.setIsFallback(1);
        msg2.setSources(null);
        msg2.setTokensUsed(200);
        msg2.setResponseTime(800);
        msg2.setFeedback(-1);

        when(craftFeedbackMapper.selectList(any())).thenReturn(List.of());
        when(qaMessageMapper.selectList(any())).thenReturn(List.of(msg1, msg2));
        when(llmUsageLogMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> feedback = collector.collectEpisodeFeedback("test");

        assertThat(feedback.get("isFallback")).isEqualTo(true); // 存在 fallback
        assertThat(feedback.get("fallbackRate")).isEqualTo(0.5);
        assertThat(feedback.get("sourceCoverage")).isEqualTo(0.5);
        assertThat(feedback.get("avgTokensUsed")).isEqualTo(150.0);
        assertThat(feedback.get("positiveFeedbackCount")).isEqualTo(1L);
        assertThat(feedback.get("negativeFeedbackCount")).isEqualTo(1L);
    }

    @Test
    void shouldCalculateCostMetrics() {
        LlmUsageLog log1 = new LlmUsageLog();
        log1.setCost(new BigDecimal("0.05"));
        log1.setInputTokens(100);
        log1.setOutputTokens(50);
        log1.setTotalTokens(150);
        log1.setDurationMs(1000);
        log1.setModel("qwen-plus");

        LlmUsageLog log2 = new LlmUsageLog();
        log2.setCost(new BigDecimal("0.10"));
        log2.setInputTokens(200);
        log2.setOutputTokens(100);
        log2.setTotalTokens(300);
        log2.setDurationMs(2000);
        log2.setModel("qwen-max");

        when(craftFeedbackMapper.selectList(any())).thenReturn(List.of());
        when(qaMessageMapper.selectList(any())).thenReturn(List.of());
        when(llmUsageLogMapper.selectList(any())).thenReturn(List.of(log1, log2));

        Map<String, Object> feedback = collector.collectEpisodeFeedback("test");

        assertThat(feedback.get("totalCost")).isEqualTo(0.15);
        assertThat(feedback.get("totalTokens")).isEqualTo(450);
        assertThat(feedback.get("inputTokens")).isEqualTo(300);
        assertThat(feedback.get("outputTokens")).isEqualTo(150);
        assertThat(feedback.get("modelSwitchCount")).isEqualTo(2);
    }

    private void mockFeedbackData() {
        CraftFeedback fb = new CraftFeedback();
        fb.setRating(4);
        when(craftFeedbackMapper.selectList(any())).thenReturn(List.of(fb));

        QaMessage msg = new QaMessage();
        msg.setIsFallback(0);
        msg.setSources("[{\"source\": \"test\"}]");
        msg.setTokensUsed(100);
        msg.setResponseTime(500);
        when(qaMessageMapper.selectList(any())).thenReturn(List.of(msg));

        LlmUsageLog log = new LlmUsageLog();
        log.setCost(new BigDecimal("0.05"));
        log.setTotalTokens(150);
        log.setDurationMs(1000);
        when(llmUsageLogMapper.selectList(any())).thenReturn(List.of(log));
    }
}

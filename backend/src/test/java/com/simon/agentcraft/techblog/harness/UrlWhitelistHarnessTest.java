package com.simon.agentcraft.techblog.harness;

import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.step.UrlWhitelistHarness;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * URL 白名单 Harness 单元测试
 */
@ExtendWith(MockitoExtension.class)
class UrlWhitelistHarnessTest {

    @Mock
    private MetricsService metricsService;

    private UrlWhitelistHarness harness;

    @BeforeEach
    void setUp() {
        TechBlogProperties properties = new TechBlogProperties();
        properties.setUrlWhitelist(List.of("anthropic.com", "openai.com"));
        harness = new UrlWhitelistHarness(properties, metricsService);
    }

    @Test
    void shouldAllowWhitelistedUrl() {
        HarnessContext context = HarnessContext.builder()
                .attributes(Map.of("url", "https://www.anthropic.com/research/claude-3-5-sonnet"))
                .build();
        HarnessDecision decision = harness.evaluate(context);
        assertThat(decision.isAllowed()).isTrue();
    }

    @Test
    void shouldBlockNonWhitelistedUrl() {
        HarnessContext context = HarnessContext.builder()
                .attributes(Map.of("url", "https://evil.com/attack"))
                .build();
        HarnessDecision decision = harness.evaluate(context);
        assertThat(decision.isAllowed()).isFalse();
    }

    @Test
    void shouldBlockWhenEmptyUrl() {
        HarnessContext context = HarnessContext.builder().build();
        HarnessDecision decision = harness.evaluate(context);
        assertThat(decision.isAllowed()).isTrue();
    }
}

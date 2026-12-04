package com.simon.agentcraft.harness;

import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.metrics.MetricsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HarnessEngineTest {

    private MetricsService metricsService;
    private HarnessEngine engine;

    @BeforeEach
    void setUp() {
        metricsService = mock(MetricsService.class);
    }

    @Test
    void shouldAllowWhenNoHarnessMatches() {
        engine = new HarnessEngine(List.of(), metricsService);
        HarnessContext ctx = HarnessContext.builder()
                .level(HarnessLevel.PRE_INPUT)
                .inputText("hello")
                .build();
        HarnessDecision decision = engine.evaluate(ctx);
        assertThat(decision.getAction()).isEqualTo(HarnessAction.ALLOW);
    }

    @Test
    void shouldBlockWhenAnyHarnessBlocks() {
        Harness blocker = new Harness() {
            @Override
            public String name() { return "blocker"; }

            @Override
            public HarnessDecision evaluate(HarnessContext context) {
                return HarnessDecision.block("blocked");
            }
        };
        Harness warner = new Harness() {
            @Override
            public String name() { return "warner"; }

            @Override
            public HarnessDecision evaluate(HarnessContext context) {
                return HarnessDecision.warn("warned");
            }
        };

        engine = new HarnessEngine(List.of(blocker, warner), metricsService);
        HarnessDecision decision = engine.evaluate(
                HarnessContext.builder().level(HarnessLevel.PRE_INPUT).inputText("x").build());

        assertThat(decision.getAction()).isEqualTo(HarnessAction.BLOCK);
    }

    @Test
    void shouldRespectLevelFilter() {
        Harness inputOnly = new Harness() {
            @Override
            public String name() { return "input-only"; }

            @Override
            public boolean supports(HarnessLevel level) {
                return level == HarnessLevel.PRE_INPUT;
            }

            @Override
            public HarnessDecision evaluate(HarnessContext context) {
                return HarnessDecision.block("input-only-block");
            }
        };

        engine = new HarnessEngine(List.of(inputOnly), metricsService);

        HarnessDecision inputDecision = engine.evaluate(
                HarnessContext.builder().level(HarnessLevel.PRE_INPUT).inputText("x").build());
        assertThat(inputDecision.getAction()).isEqualTo(HarnessAction.BLOCK);

        HarnessDecision outputDecision = engine.evaluate(
                HarnessContext.builder().level(HarnessLevel.POST_OUTPUT).outputText("x").build());
        assertThat(outputDecision.getAction()).isEqualTo(HarnessAction.ALLOW);
    }
}

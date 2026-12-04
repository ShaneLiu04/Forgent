package com.simon.agentcraft.loop.engine;

import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import com.simon.agentcraft.memory.SharedMemoryBus;
import com.simon.agentcraft.metrics.MetricsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LoopEngineTest {

    private MetricsService metricsService;
    private SharedMemoryBus sharedMemoryBus;
    private LoopEngine loopEngine;

    @BeforeEach
    void setUp() {
        metricsService = mock(MetricsService.class);
        sharedMemoryBus = mock(SharedMemoryBus.class);
    }

    @Test
    void shouldCompleteWhenNoLoopInterrupts() {
        Loop passThrough = new Loop() {
            @Override
            public String name() { return "pass"; }

            @Override
            public LoopOutcome evaluate(LoopContext context) {
                return LoopOutcome.continueLoop("pass");
            }
        };
        loopEngine = new LoopEngine(List.of(passThrough), metricsService, sharedMemoryBus);

        LoopContext ctx = LoopContext.builder().maxRounds(3).build();
        LoopOutcome outcome = loopEngine.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.COMPLETE);
        assertThat(ctx.getCurrentRound()).isEqualTo(1);
    }

    @Test
    void shouldAbortWhenLoopAborts() {
        Loop aborter = new Loop() {
            @Override
            public String name() { return "abort"; }

            @Override
            public LoopOutcome evaluate(LoopContext context) {
                return LoopOutcome.abort("budget");
            }
        };
        loopEngine = new LoopEngine(List.of(aborter), metricsService, sharedMemoryBus);

        LoopContext ctx = LoopContext.builder().maxRounds(3).build();
        LoopOutcome outcome = loopEngine.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.ABORT);
    }

    private static Loop fixed(String name, LoopOutcome outcome) {
        return new Loop() {
            @Override
            public String name() { return name; }

            @Override
            public LoopOutcome evaluate(LoopContext context) {
                return outcome;
            }
        };
    }

    @Test
    void shouldAbortWhenAnotherRoundIsNeededButRoundsExhausted() {
        loopEngine = new LoopEngine(List.of(fixed("reviewer", LoopOutcome.replan("质量不达标"))),
                metricsService, sharedMemoryBus);
        LoopContext ctx = LoopContext.builder().maxRounds(2).currentRound(1).build();

        LoopOutcome outcome = loopEngine.evaluate(ctx);

        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.ABORT);
        assertThat(outcome.getReason()).contains("REPLAN");
    }

    @Test
    void shouldKeepSuccessfulResultEvenOnLastRound() {
        loopEngine = new LoopEngine(List.of(fixed("pass", LoopOutcome.continueLoop("ok"))),
                metricsService, sharedMemoryBus);
        LoopContext ctx = LoopContext.builder().maxRounds(2).currentRound(1).build();

        assertThat(loopEngine.evaluate(ctx).getStatus()).isEqualTo(LoopStatus.COMPLETE);
    }

    @Test
    void laterLoopsRunWhenEarlierLoopsPass() {
        Loop reviewer = spy(fixed("reviewer", LoopOutcome.replan("遗漏来源")));
        loopEngine = new LoopEngine(List.of(fixed("otac", LoopOutcome.continueLoop("结构通过")), reviewer),
                metricsService, sharedMemoryBus);
        LoopContext ctx = LoopContext.builder().maxRounds(3).build();

        LoopOutcome outcome = loopEngine.evaluate(ctx);

        verify(reviewer).evaluate(ctx);
        assertThat(outcome.getStatus()).isEqualTo(LoopStatus.REPLAN);
    }
}

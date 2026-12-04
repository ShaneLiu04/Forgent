package com.simon.agentcraft.metrics;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MetricsServiceTest {

    private SimpleMeterRegistry registry;
    private MetricsService metricsService;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metricsService = new MetricsService(registry);
    }

    @Test
    void recordRetrievalLatencyCreatesTimer() {
        metricsService.record(MetricsService.RAG_RETRIEVAL_DURATION, 120, "mode", "hybrid");
        Timer timer = registry.find(MetricsService.RAG_RETRIEVAL_DURATION).tag("mode", "hybrid").timer();
        assertNotNull(timer);
        assertEquals(1, timer.count());
        assertEquals(120, timer.totalTime(TimeUnit.MILLISECONDS), 0.1);
    }

    @Test
    void recordLlmLatencyCreatesTimer() {
        metricsService.record(MetricsService.LLM_GENERATION_DURATION, 350);
        Timer timer = registry.find(MetricsService.LLM_GENERATION_DURATION).timer();
        assertNotNull(timer);
        assertEquals(1, timer.count());
    }

    @Test
    void recordSelfReflectionCreatesCounter() {
        metricsService.increment("rag.reflection.total", "round", "1", "passed", "true");
        metricsService.increment("rag.reflection.total", "round", "1", "passed", "false");
        assertEquals(2, registry.find("rag.reflection.total").counters().size());
    }
}

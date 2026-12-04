package com.simon.agentcraft.openclaw;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.openclaw.api.OpenClawEvent;
import com.simon.agentcraft.openclaw.api.OpenClawRequest;
import com.simon.agentcraft.openclaw.api.OpenClawResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * OpenClaw 网关单元测试
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpenClawGatewayTest {

    @Mock
    private CraftEngine craftEngine;

    @Mock
    private HarnessEngine harnessEngine;

    @Mock
    private MetricsService metricsService;

    @Mock
    private RestTemplate restTemplate;

    private OpenClawGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = new OpenClawGateway(craftEngine, harnessEngine, metricsService, restTemplate);
        when(harnessEngine.evaluateInput(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(HarnessDecision.allow());
        when(craftEngine.execute(anyString(), anyString(), any(), any()))
                .thenReturn("craft-001");
        when(restTemplate.postForEntity(anyString(), any(OpenClawEvent.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("ok"));
    }

    @Test
    void shouldEmitAcceptedEventOnSubmit() {
        OpenClawRequest request = new OpenClawRequest();
        request.setCallerId("agent-001");
        request.setCorrelationId("corr-001");
        request.setGoal("测试目标");
        request.setCallbackUrl("https://example.com/callback");

        gateway.submit(request);

        await().atMost(2, TimeUnit.SECONDS).untilAsserted(() ->
                verify(restTemplate, atLeastOnce())
                        .postForEntity(eq("https://example.com/callback"), any(OpenClawEvent.class), eq(String.class)));
    }

    @Test
    void shouldEmitBlockedEventWhenHarnessBlocks() {
        when(harnessEngine.evaluateInput(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(HarnessDecision.block("含敏感词"));

        OpenClawRequest request = new OpenClawRequest();
        request.setCallerId("agent-001");
        request.setCorrelationId("corr-blocked");
        request.setGoal("测试目标");
        request.setCallbackUrl("https://example.com/callback");

        OpenClawResponse response = gateway.submit(request);

        assertEquals("BLOCKED", response.getStatus());
        await().atMost(2, TimeUnit.SECONDS).untilAsserted(() ->
                verify(restTemplate, atLeastOnce())
                        .postForEntity(eq("https://example.com/callback"), argThat(e -> {
                            OpenClawEvent event = (OpenClawEvent) e;
                            return "blocked".equals(event.getEventType()) && "含敏感词".equals(event.getPayload().get("reason"));
                        }), eq(String.class)));
    }

    @Test
    void shouldEmitExplicitCallbackEvent() {
        OpenClawRequest request = new OpenClawRequest();
        request.setCallerId("agent-001");
        request.setCorrelationId("corr-001");
        request.setGoal("测试目标");
        request.setCallbackUrl("https://example.com/callback");

        gateway.submit(request);

        gateway.emitEvent("corr-001", OpenClawEvent.builder()
                .correlationId("corr-001")
                .eventType("completed")
                .build());

        await().atMost(2, TimeUnit.SECONDS).untilAsserted(() ->
                verify(restTemplate, atLeast(2))
                        .postForEntity(eq("https://example.com/callback"), any(OpenClawEvent.class), eq(String.class)));
    }
}

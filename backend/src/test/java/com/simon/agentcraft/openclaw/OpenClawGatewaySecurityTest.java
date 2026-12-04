package com.simon.agentcraft.openclaw;

import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.openclaw.api.OpenClawRequest;
import com.simon.agentcraft.openclaw.api.OpenClawResponse;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OpenClawGatewaySecurityTest {

    private final CraftEngine craftEngine = mock(CraftEngine.class);
    private final HarnessEngine harnessEngine = mock(HarnessEngine.class);
    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final OpenClawGateway gateway =
            new OpenClawGateway(craftEngine, harnessEngine, mock(MetricsService.class), restTemplate);

    private static OpenClawRequest request(String callbackUrl) {
        OpenClawRequest request = new OpenClawRequest();
        request.setCallerId("42");
        request.setCorrelationId("corr-ssrf");
        request.setGoal("目标");
        request.setCallbackUrl(callbackUrl);
        return request;
    }

    @Test
    void rejectsInternalCallbackUrlBeforeExecuting() {
        OpenClawResponse response = gateway.submit(request("http://169.254.169.254/latest/meta-data/"));

        assertEquals("REJECTED", response.getStatus());
        verifyNoInteractions(craftEngine, restTemplate);
    }

    @Test
    void externalCallerIsNamespacedSoItCannotImpersonateLocalUser() {
        when(harnessEngine.evaluateInput(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(HarnessDecision.allow());
        when(craftEngine.execute(anyString(), anyString(), any(), any())).thenReturn("craft-1");

        gateway.submit(request(null));

        verify(craftEngine).execute(eq("openclaw:42"), eq("目标"), any(), any());
    }
}

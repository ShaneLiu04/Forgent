package com.simon.agentcraft.openclaw;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.openclaw.api.OpenClawRequest;
import com.simon.agentcraft.openclaw.api.OpenClawResponse;
import com.simon.agentcraft.openclaw.interop.AgentCallbackHandler;
import com.simon.agentcraft.openclaw.interop.AgentRegistryService;
import com.simon.agentcraft.openclaw.interop.AgentTaskDelegator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * OpenClaw 接入控制器单元测试
 */
@ExtendWith(MockitoExtension.class)
class OpenClawControllerTest {

    @Mock
    private OpenClawGateway openClawGateway;
    @Mock
    private AgentRegistryService registryService;
    @Mock
    private AgentTaskDelegator taskDelegator;
    @Mock
    private AgentCallbackHandler callbackHandler;

    private OpenClawController controller;

    @BeforeEach
    void setUp() {
        controller = new OpenClawController(openClawGateway, registryService, taskDelegator, callbackHandler);
        ReflectionTestUtils.setField(controller, "configuredApiKey", "test-key");
    }

    @Test
    void shouldRejectMissingApiKey() {
        Result<OpenClawResponse> result = controller.submitTask(null, validRequest());
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), result.getCode());
        verify(openClawGateway, never()).submit(any());
    }

    @Test
    void shouldRejectInvalidApiKey() {
        Result<OpenClawResponse> result = controller.submitTask("wrong-key", validRequest());
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), result.getCode());
        verify(openClawGateway, never()).submit(any());
    }

    @Test
    void shouldAcceptValidApiKey() {
        OpenClawRequest request = validRequest();
        OpenClawResponse response = OpenClawResponse.builder()
                .craftId("craft-001")
                .status("ACCEPTED")
                .build();
        when(openClawGateway.submit(request)).thenReturn(response);

        Result<OpenClawResponse> result = controller.submitTask("test-key", request);
        assertEquals(200, result.getCode());
        assertEquals("craft-001", result.getData().getCraftId());
    }

    private OpenClawRequest validRequest() {
        OpenClawRequest request = new OpenClawRequest();
        request.setCallerId("agent-001");
        request.setCorrelationId("req-001");
        request.setGoal("生成一份 AI 行业研究报告");
        return request;
    }
}

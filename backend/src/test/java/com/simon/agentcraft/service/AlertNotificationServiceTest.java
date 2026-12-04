package com.simon.agentcraft.service;

import com.simon.agentcraft.entity.dto.AlertmanagerAlertDTO;
import com.simon.agentcraft.entity.dto.AlertmanagerWebhookDTO;
import com.simon.agentcraft.entity.vo.AlertEventVO;
import com.simon.agentcraft.service.alert.AlertChannel;
import com.simon.agentcraft.service.impl.AlertNotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class AlertNotificationServiceTest {

    private AlertNotificationService service;
    private List<AlertChannel> channels;
    private AlertChannel mockChannel;

    @BeforeEach
    void setUp() {
        mockChannel = mock(AlertChannel.class);
        when(mockChannel.getName()).thenReturn("mock");
        when(mockChannel.isEnabled()).thenReturn(true);
        channels = new ArrayList<>(List.of(mockChannel));
        service = new AlertNotificationServiceImpl(channels);
    }

    @Test
    void shouldStoreFiringAlert() {
        AlertmanagerWebhookDTO payload = samplePayload("firing");
        int processed = service.handleWebhook(payload);

        assertThat(processed).isEqualTo(1);
        List<AlertEventVO> events = service.recentEvents(10);
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getStatus()).isEqualTo("firing");
        assertThat(events.get(0).getSeverity()).isEqualTo("critical");
        assertThat(events.get(0).getAlertName()).isEqualTo("AgentCraftHighJvmHeapUsage");
        assertThat(events.get(0).getSummary()).isEqualTo("JVM heap high");
    }

    @Test
    void shouldDispatchFiringAlertToEnabledChannels() {
        service.handleWebhook(samplePayload("firing"));
        verify(mockChannel, times(1)).send(any(AlertEventVO.class));
    }

    @Test
    void shouldNotDispatchResolvedAlert() {
        service.handleWebhook(samplePayload("resolved"));
        verify(mockChannel, never()).send(any(AlertEventVO.class));
    }

    @Test
    void shouldDispatchToSpecificChannelOnly() {
        AlertChannel dingtalk = mock(AlertChannel.class);
        when(dingtalk.getName()).thenReturn("dingtalk");
        when(dingtalk.isEnabled()).thenReturn(true);
        channels.add(dingtalk);

        AlertEventVO event = AlertEventVO.builder()
                .fingerprint("fp-001")
                .alertName("TestAlert")
                .status("firing")
                .severity("warning")
                .summary("Test")
                .build();

        service.dispatchToChannel(event, "dingtalk");
        verify(dingtalk, times(1)).send(event);
        verify(mockChannel, never()).send(any());
    }

    @Test
    void shouldUpdateExistingAlertByFingerprint() {
        AlertmanagerWebhookDTO payload = samplePayload("firing");
        service.handleWebhook(payload);

        AlertmanagerWebhookDTO resolved = samplePayload("resolved");
        service.handleWebhook(resolved);

        List<AlertEventVO> events = service.recentEvents(10);
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getStatus()).isEqualTo("resolved");
    }

    @Test
    void shouldAcknowledgeAlert() {
        service.handleWebhook(samplePayload("firing"));
        String fingerprint = service.recentEvents(1).get(0).getFingerprint();

        boolean removed = service.acknowledge(fingerprint);

        assertThat(removed).isTrue();
        assertThat(service.recentEvents(10)).isEmpty();
    }

    @Test
    void shouldIgnoreEmptyPayload() {
        assertThat(service.handleWebhook(null)).isZero();
        assertThat(service.handleWebhook(new AlertmanagerWebhookDTO())).isZero();
    }

    @Test
    void shouldHandleChannelExceptionGracefully() {
        doThrow(new RuntimeException("boom")).when(mockChannel).send(any());
        service.handleWebhook(samplePayload("firing"));
        // 无异常抛出即通过
        assertThat(service.recentEvents(10)).hasSize(1);
    }

    private AlertmanagerWebhookDTO samplePayload(String status) {
        AlertmanagerAlertDTO alert = new AlertmanagerAlertDTO();
        alert.setStatus(status);
        alert.setFingerprint("fp-heap-001");
        alert.setLabels(Map.of(
                "alertname", "AgentCraftHighJvmHeapUsage",
                "severity", "critical"
        ));
        alert.setAnnotations(Map.of(
                "summary", "JVM heap high",
                "description", "Heap usage is above threshold"
        ));
        alert.setStartsAt("2024-01-01T00:00:00Z");
        if ("resolved".equals(status)) {
            alert.setEndsAt("2024-01-01T00:05:00Z");
        }

        AlertmanagerWebhookDTO payload = new AlertmanagerWebhookDTO();
        payload.setVersion("4");
        payload.setStatus(status);
        payload.setExternalURL("http://localhost:9093");
        payload.setAlerts(List.of(alert));
        return payload;
    }
}

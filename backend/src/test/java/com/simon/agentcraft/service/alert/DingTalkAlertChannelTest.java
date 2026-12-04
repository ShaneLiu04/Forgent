package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DingTalkAlertChannelTest {

    @Test
    void shouldBuildMarkdownPayloadWithKeyword() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        AlertChannelProperties properties = new AlertChannelProperties();
        AlertChannelProperties.Webhook dingtalk = new AlertChannelProperties.Webhook();
        dingtalk.setEnabled(true);
        dingtalk.setUrl("https://oapi.dingtalk.com/robot/send?access_token=test");
        dingtalk.setKeyword("告警");
        dingtalk.setAtMobiles(List.of("13800138000"));
        properties.setDingtalk(dingtalk);

        DingTalkAlertChannel channel = new DingTalkAlertChannel(restTemplate, properties);
        Map<String, Object> payload = channel.buildPayload(sampleEvent());

        assertThat(payload.get("msgtype")).isEqualTo("markdown");
        Map<String, Object> markdown = (Map<String, Object>) payload.get("markdown");
        assertThat(markdown.get("title").toString()).contains("告警");
        assertThat(markdown.get("text").toString()).contains("@13800138000");
    }

    @Test
    void shouldSkipWhenDisabled() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        AlertChannelProperties properties = new AlertChannelProperties();

        DingTalkAlertChannel channel = new DingTalkAlertChannel(restTemplate, properties);
        channel.send(sampleEvent());

        verify(restTemplate, never()).postForEntity(any(), any(), any());
    }

    private AlertEventVO sampleEvent() {
        return AlertEventVO.builder()
                .fingerprint("fp-001")
                .alertName("HighCPU")
                .status("firing")
                .severity("critical")
                .summary("CPU usage high")
                .description("CPU usage above 90%")
                .startsAt(Instant.parse("2024-01-01T00:00:00Z"))
                .build();
    }
}

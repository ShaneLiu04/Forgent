package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class AlertMessageFormatterTest {

    @Test
    void shouldFormatSummary() {
        AlertEventVO event = sampleEvent();
        assertThat(AlertMessageFormatter.summary(event)).isEqualTo("[HighCPU/critical] CPU usage high");
    }

    @Test
    void shouldFormatMarkdown() {
        AlertEventVO event = sampleEvent();
        String md = AlertMessageFormatter.markdown(event);
        assertThat(md).contains("## [HighCPU/critical] CPU usage high");
        assertThat(md).contains("CPU usage above 90%");
        assertThat(md).contains("firing");
        assertThat(md).contains("critical");
    }

    @Test
    void shouldFormatSmsTextWithLengthLimit() {
        AlertEventVO event = sampleEvent();
        event.setDescription("A".repeat(300));
        String sms = AlertMessageFormatter.smsText(event);
        assertThat(sms.length()).isLessThanOrEqualTo(203);
        assertThat(sms).endsWith("...");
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
                .externalURL("http://localhost:9093")
                .build();
    }
}

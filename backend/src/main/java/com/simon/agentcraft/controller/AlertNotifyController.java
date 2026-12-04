package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.dto.AlertmanagerAlertDTO;
import com.simon.agentcraft.entity.dto.AlertmanagerWebhookDTO;
import com.simon.agentcraft.entity.vo.AlertEventVO;
import com.simon.agentcraft.service.AlertNotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 告警真实通道转发端点。
 *
 * <p>Alertmanager 的 {@code webhook_configs} 指向此处，由后端将标准 Alertmanager 负载
 * 转换为钉钉 / 企业微信 / 飞书 / 短信等通道所需格式后转发。这样可以在不修改 Alertmanager
 * 原生行为的前提下，统一维护各平台的签名、模板与限流逻辑。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/internal/alerts")
@RequiredArgsConstructor
public class AlertNotifyController {

    private final AlertNotificationService alertNotificationService;

    /**
     * 按通道名称转发告警。
     *
     * @param channel 通道名称：dingtalk / wechat_work / feishu / sms / email
     * @param payload Alertmanager 原始负载
     */
    @PostMapping("/notify/{channel}")
    public Result<Integer> notifyChannel(@PathVariable String channel,
                                         @Valid @RequestBody AlertmanagerWebhookDTO payload) {
        List<AlertmanagerAlertDTO> alerts = payload.getAlerts();
        if (alerts == null || alerts.isEmpty()) {
            return Result.success(0);
        }

        int processed = 0;
        for (AlertmanagerAlertDTO alert : alerts) {
            AlertEventVO event = toEvent(alert, payload.getExternalURL());
            if (event == null) continue;
            alertNotificationService.dispatchToChannel(event, channel);
            processed++;
        }
        log.info("[AlertNotify] 转发 {} 条告警到通道 {}", processed, channel);
        return Result.success(processed);
    }

    private AlertEventVO toEvent(AlertmanagerAlertDTO alert, String externalURL) {
        if (alert == null) return null;
        String fingerprint = alert.getFingerprint();
        if (fingerprint == null || fingerprint.isBlank()) {
            fingerprint = String.valueOf(System.identityHashCode(alert));
        }
        return AlertEventVO.builder()
                .fingerprint(fingerprint)
                .alertName(alert.getLabels() != null ? alert.getLabels().getOrDefault("alertname", "unknown") : "unknown")
                .status(alert.getStatus())
                .severity(alert.getLabels() != null ? alert.getLabels().getOrDefault("severity", "warning") : "warning")
                .summary(alert.getAnnotations() != null ? alert.getAnnotations().getOrDefault("summary", "告警触发") : "告警触发")
                .description(alert.getAnnotations() != null ? alert.getAnnotations().getOrDefault("description", "") : "")
                .labels(alert.getLabels())
                .startsAt(parseInstant(alert.getStartsAt()))
                .endsAt(parseInstant(alert.getEndsAt()))
                .externalURL(externalURL)
                .receivedAt(java.time.Instant.now())
                .build();
    }

    private java.time.Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return java.time.Instant.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            log.warn("[AlertNotify] 无法解析时间字符串: {}", value);
            return null;
        }
    }
}

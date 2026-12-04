package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.entity.dto.AlertmanagerAlertDTO;
import com.simon.agentcraft.entity.dto.AlertmanagerWebhookDTO;
import com.simon.agentcraft.entity.vo.AlertEventVO;
import com.simon.agentcraft.service.AlertNotificationService;
import com.simon.agentcraft.service.alert.AlertChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.stream.Collectors;

/**
 * 告警通知服务实现。
 *
 * <p>当前采用内存级环形队列存储最近告警，适用于中小规模部署；
 * 所有 firing 事件会异步分发到已启用的真实通知通道（钉钉/企业微信/飞书/短信/邮件）。
 * 生产环境可进一步扩展为写入消息队列、数据库或企业微信/钉钉/邮件通道。</p>
 */
@Slf4j
@Service
public class AlertNotificationServiceImpl implements AlertNotificationService {

    /** 保留最近告警事件的最大数量 */
    private static final int MAX_RETAINED_EVENTS = 200;

    private final ConcurrentLinkedDeque<AlertEventVO> events = new ConcurrentLinkedDeque<>();
    private final ConcurrentHashMap<String, AlertEventVO> index = new ConcurrentHashMap<>();
    private final List<AlertChannel> channels;

    public AlertNotificationServiceImpl(List<AlertChannel> channels) {
        this.channels = channels != null ? channels : Collections.emptyList();
    }

    @Override
    public int handleWebhook(AlertmanagerWebhookDTO payload) {
        if (payload == null || payload.getAlerts() == null || payload.getAlerts().isEmpty()) {
            log.debug("[AlertNotification] 收到空告警负载，忽略");
            return 0;
        }

        int processed = 0;
        Instant now = Instant.now();
        for (AlertmanagerAlertDTO alert : payload.getAlerts()) {
            AlertEventVO event = normalize(alert, payload.getExternalURL(), now);
            if (event == null) continue;

            AlertEventVO existing = index.put(event.getFingerprint(), event);
            if (existing != null) {
                events.remove(existing);
            }
            events.addFirst(event);
            processed++;

            if ("firing".equalsIgnoreCase(event.getStatus())) {
                log.warn("[AlertNotification] 收到 firing 告警: name={}, severity={}, summary={}",
                        event.getAlertName(), event.getSeverity(), event.getSummary());
                // 仅对 firing 事件触发真实通知通道，避免 resolved 重复打扰
                dispatchToChannels(event);
            } else {
                log.info("[AlertNotification] 告警状态更新: name={}, status={}",
                        event.getAlertName(), event.getStatus());
            }
        }

        evictOverflow();
        return processed;
    }

    @Override
    public List<AlertEventVO> recentEvents(int limit) {
        if (limit <= 0) return Collections.emptyList();
        return events.stream()
                .limit(limit)
                .collect(Collectors.toList());
    }

    @Override
    public boolean acknowledge(String fingerprint) {
        if (fingerprint == null || fingerprint.isBlank()) return false;
        AlertEventVO removed = index.remove(fingerprint);
        if (removed != null) {
            events.remove(removed);
            log.info("[AlertNotification] 告警已确认并移除: fingerprint={}", fingerprint);
            return true;
        }
        return false;
    }

    @Override
    public void dispatchToChannels(AlertEventVO event) {
        if (event == null || channels.isEmpty()) {
            return;
        }
        for (AlertChannel channel : channels) {
            dispatchSafely(channel, event);
        }
    }

    @Override
    public void dispatchToChannel(AlertEventVO event, String channelName) {
        if (event == null || channelName == null) {
            return;
        }
        channels.stream()
                .filter(c -> channelName.equalsIgnoreCase(c.getName()))
                .findFirst()
                .ifPresent(c -> dispatchSafely(c, event));
    }

    private void dispatchSafely(AlertChannel channel, AlertEventVO event) {
        try {
            channel.send(event);
        } catch (Exception e) {
            log.error("[AlertNotification] 分发到通道 {} 失败: alertName={}",
                    channel.getName(), event.getAlertName(), e);
        }
    }

    private AlertEventVO normalize(AlertmanagerAlertDTO alert, String externalURL, Instant receivedAt) {
        if (alert == null) return null;
        Map<String, String> labels = alert.getLabels() != null ? alert.getLabels() : Collections.emptyMap();
        Map<String, String> annotations = alert.getAnnotations() != null ? alert.getAnnotations() : Collections.emptyMap();

        String fingerprint = alert.getFingerprint();
        if (fingerprint == null || fingerprint.isBlank()) {
            fingerprint = fallbackFingerprint(alert);
        }

        return AlertEventVO.builder()
                .fingerprint(fingerprint)
                .alertName(labels.getOrDefault("alertname", "unknown"))
                .status(alert.getStatus())
                .severity(labels.getOrDefault("severity", "warning"))
                .summary(annotations.getOrDefault("summary", "告警触发"))
                .description(annotations.getOrDefault("description", ""))
                .labels(labels)
                .startsAt(parseInstant(alert.getStartsAt()))
                .endsAt(parseInstant(alert.getEndsAt()))
                .externalURL(externalURL)
                .receivedAt(receivedAt)
                .build();
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (Exception e) {
            log.warn("[AlertNotification] 无法解析时间: {}", value);
            return null;
        }
    }

    private String fallbackFingerprint(AlertmanagerAlertDTO alert) {
        Map<String, String> labels = alert.getLabels();
        if (labels == null) return String.valueOf(System.identityHashCode(alert));
        return labels.entrySet().stream()
                .sorted(Comparator.comparing(Map.Entry::getKey))
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(", "));
    }

    private void evictOverflow() {
        while (events.size() > MAX_RETAINED_EVENTS) {
            AlertEventVO oldest = events.pollLast();
            if (oldest != null) {
                index.remove(oldest.getFingerprint(), oldest);
            }
        }
    }
}

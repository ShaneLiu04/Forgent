package com.simon.agentcraft.entity.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Alertmanager webhook v0.21+ 标准推送负载。
 *
 * <p>参考文档：https://prometheus.io/docs/alerting/latest/configuration/#webhook_config</p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AlertmanagerWebhookDTO {

    private String version;
    private String groupKey;
    private String status;
    private String receiver;
    private Map<String, String> groupLabels;
    private Map<String, String> commonLabels;
    private Map<String, String> commonAnnotations;
    private String externalURL;
    private List<AlertmanagerAlertDTO> alerts;
    private int truncatedAlerts;

    /**
     * 判断当前批次中是否包含处于 firing 状态的告警。
     */
    public boolean hasFiringAlerts() {
        if (alerts == null) return false;
        return alerts.stream().anyMatch(a -> "firing".equalsIgnoreCase(a.getStatus()));
    }
}

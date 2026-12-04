package com.simon.agentcraft.entity.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.Map;

/**
 * Alertmanager webhook 中的单条告警对象。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AlertmanagerAlertDTO {

    private String status;
    private Map<String, String> labels;
    private Map<String, String> annotations;
    private String startsAt;
    private String endsAt;
    private String generatorURL;
    private String fingerprint;
}

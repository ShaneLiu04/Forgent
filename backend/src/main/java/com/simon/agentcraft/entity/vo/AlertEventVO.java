package com.simon.agentcraft.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * 已接收并归一化后的告警事件，用于管理后台展示与实时推送。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertEventVO {

    /** 告警指纹，用于去重与静默 */
    private String fingerprint;

    /** 告警名称 */
    private String alertName;

    /** 状态：firing / resolved */
    private String status;

    /** 严重等级：critical / warning / info */
    private String severity;

    /** 告警摘要 */
    private String summary;

    /** 告警详情描述 */
    private String description;

    /** 来源 Prometheus job / instance 等标签 */
    private Map<String, String> labels;

    /** 开始时间 */
    private Instant startsAt;

    /** 恢复时间 */
    private Instant endsAt;

    /** Alertmanager 外部地址 */
    private String externalURL;

    /** 接收到告警的时间 */
    private Instant receivedAt;
}

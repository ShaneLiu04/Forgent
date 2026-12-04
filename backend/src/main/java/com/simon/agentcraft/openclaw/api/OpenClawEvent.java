package com.simon.agentcraft.openclaw.api;

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * OpenClaw 异步事件
 */
@Data
@Builder
public class OpenClawEvent {

    /** 事件类型：plan / step / checkpoint / loop_round / harness_decision / done / error */
    private String eventType;

    /** 任务 ID */
    private String craftId;

    /** 关联 ID */
    private String correlationId;

    /** 事件数据 */
    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();

    /** 时间戳 */
    private long timestamp;
}

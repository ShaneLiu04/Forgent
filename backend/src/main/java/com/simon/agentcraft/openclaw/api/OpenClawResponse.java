package com.simon.agentcraft.openclaw.api;

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * OpenClaw 同步响应
 */
@Data
@Builder
public class OpenClawResponse {

    /** 任务 ID */
    private String craftId;

    /** 状态：ACCEPTED / RUNNING / COMPLETED / FAILED / BLOCKED / WAITING_HUMAN */
    private String status;

    /** 结果输出（同步完成时返回） */
    private String output;

    /** 原因说明 */
    private String reason;

    /** 扩展元数据 */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();
}

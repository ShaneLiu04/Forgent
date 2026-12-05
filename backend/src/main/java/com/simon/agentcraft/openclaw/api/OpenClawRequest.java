package com.simon.agentcraft.openclaw.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenClaw 外部接入请求
 */
@Data
public class OpenClawRequest {

    /** 调用方唯一标识 */
    @NotBlank(message = "callerId 不能为空")
    @Size(max = 64, message = "callerId 长度不能超过 64")
    private String callerId;

    /** 关联 ID，用于异步回调匹配 */
    @NotBlank(message = "correlationId 不能为空")
    @Size(max = 128, message = "correlationId 长度不能超过 128")
    private String correlationId;

    /** 用户目标 */
    @NotBlank(message = "goal 不能为空")
    @Size(max = 8000, message = "goal 长度不能超过 8000")
    private String goal;

    /** 知识库范围 */
    @Size(max = 50, message = "kbIds 最多 50 个")
    private List<Long> kbIds = new ArrayList<>();

    /** 外部上下文（如历史消息、用户画像） */
    private Map<String, Object> context = new HashMap<>();

    /** 约束条件（预算、超时、质量阈值等） */
    private Map<String, Object> constraints = new HashMap<>();

    /** 异步回调地址 */
    private String callbackUrl;

    /** 最大执行时间（秒） */
    @Min(value = 1, message = "ttlSeconds 不能小于 1")
    @Max(value = 3600, message = "ttlSeconds 不能超过 3600")
    private int ttlSeconds = 300;

    /** 所需能力列表 */
    @Size(max = 20, message = "requiredCapabilities 最多 20 个")
    private List<String> requiredCapabilities = new ArrayList<>();
}

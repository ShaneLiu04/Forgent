package com.simon.agentcraft.openclaw.interop;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Agent 间协作配置属性
 *
 * <p>从 application.yml / application.properties 读取 openclaw.interop 前缀的配置。</p>
 */
@Data
@ConfigurationProperties("openclaw.interop")
public class AgentInteropProperties {

    /** 最大委托超时（毫秒），默认 120 秒 */
    private long maxDelegateTimeoutMs = 120000L;

    /** HTTP 连接超时（毫秒），默认 10 秒 */
    private long connectTimeoutMs = 10000L;

    /** 心跳检查间隔（毫秒），默认 5 分钟 */
    private long heartbeatCheckIntervalMs = 300000L;

    /** 任务委托重试次数，默认 3 次 */
    private int maxRetryCount = 3;

    /** 回调 URL 前缀（用于生成系统回调地址） */
    private String callbackUrlPrefix = "https://agentcraft.example.com/api/openclaw/agents/callback";

    /** 是否启用签名校验 */
    private boolean signatureEnabled = true;

    /** 已废弃：回调签名密钥统一由 agentcraft.openclaw.hmac-secret（OPENCLAW_HMAC_SECRET）提供，不再有内置默认值 */
    @Deprecated
    private String signatureSecret = "";
}

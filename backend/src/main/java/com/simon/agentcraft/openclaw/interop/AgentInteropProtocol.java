package com.simon.agentcraft.openclaw.interop;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 间协作协议规范
 *
 * <p>定义跨平台 Agent 互调的核心数据结构，支持 AgentCraft 与 CrewAI、AutoGen、Dify 等
 * 外部 Agent 平台之间的任务委托与结果回调。</p>
 */
public class AgentInteropProtocol {

    /**
     * 跨平台任务结构
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgentTask implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 任务唯一标识 */
        private String taskId;

        /** 源平台（发起方） */
        private String sourcePlatform;

        /** 目标平台（接收方） */
        private String targetPlatform;

        /** 任务目标 */
        private String goal;

        /** 任务上下文 */
        @Builder.Default
        private Map<String, Object> context = new HashMap<>();

        /** 异步回调地址 */
        private String callbackUrl;

        /** 最大执行超时（毫秒） */
        @Builder.Default
        private long timeoutMs = 120000L;

        /** 任务优先级（0-10，数值越大优先级越高） */
        @Builder.Default
        private int priority = 5;

        /** 关联的 Craft ID（AgentCraft 内部使用） */
        private String craftId;

        /** 用户 ID */
        private String userId;

        /** 任务类型 */
        private String taskType;

        /** 所需能力列表 */
        @Builder.Default
        private List<String> requiredCapabilities = List.of();
    }

    /**
     * 跨平台任务结果
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgentTaskResult implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 对应任务 ID */
        private String taskId;

        /** 执行状态：PENDING / RUNNING / COMPLETED / FAILED / TIMEOUT */
        private String status;

        /** 结果输出 */
        private String output;

        /** 执行指标（token 消耗、耗时等） */
        @Builder.Default
        private Map<String, Object> metrics = new HashMap<>();

        /** 执行追踪信息 */
        @Builder.Default
        private List<String> trace = List.of();

        /** 错误信息（失败时） */
        private String error;

        /** 时间戳 */
        @Builder.Default
        private long timestamp = System.currentTimeMillis();
    }

    /**
     * Agent 能力描述
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgentCapability implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 能力名称 */
        private String name;

        /** 能力描述 */
        private String description;

        /** 支持的工具列表 */
        @Builder.Default
        private List<String> tools = List.of();

        /** 输入/输出 Schema */
        @Builder.Default
        private Map<String, Object> schemas = new HashMap<>();
    }

    /**
     * 外部 Agent 注册信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgentRegistration implements Serializable {

        private static final long serialVersionUID = 1L;

        /** Agent 唯一标识 */
        private String agentId;

        /** 所属平台 */
        private String platform;

        /** 平台端点（HTTP API 地址） */
        private String endpoint;

        /** 能力列表 */
        @Builder.Default
        private List<AgentCapability> capabilities = List.of();

        /** 认证令牌（用于回调校验） */
        private String authToken;

        /** 注册时间戳 */
        @Builder.Default
        private long registeredAt = System.currentTimeMillis();

        /** 最后心跳时间 */
        @Builder.Default
        private long lastHeartbeat = System.currentTimeMillis();

        /** 状态：ACTIVE / INACTIVE / OFFLINE */
        @Builder.Default
        private String status = "ACTIVE";
    }
}

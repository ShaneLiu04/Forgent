package com.simon.agentcraft.config;

/**
 * AI 模型提供者类型枚举
 *
 * <p>区分云端模型与私有化本地模型，用于 AiConfigHolder 根据 providerType 构建对应的 ChatModel 实例。</p>
 */
public enum AiModelProviderType {

    /** 云端模型：DashScope / Bailian / OpenAI 等 */
    CLOUD,

    /** vLLM 私有化部署：OpenAI-compatible API */
    VLLM,

    /** Ollama 本地模型：OpenAI-compatible API (/v1) */
    OLLAMA,

    /** 通用本地模型：任意 OpenAI-compatible 本地服务 */
    LOCAL;

    /**
     * 解析字符串为枚举值，忽略大小写，无法解析时返回 CLOUD
     */
    public static AiModelProviderType fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return CLOUD;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return CLOUD;
        }
    }

    /**
     * 判断是否为本地模型类型（vLLM / Ollama / LOCAL）
     */
    public boolean isLocal() {
        return this == VLLM || this == OLLAMA || this == LOCAL;
    }
}

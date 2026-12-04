package com.simon.agentcraft.model;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * 模型配置实体
 *
 * <p>对应 application.yml 中的 agentcraft.models 节点，支持多模型配置：</p>
 * <pre>
 * agentcraft:
 *   models:
 *     qwen-plus:
 *       modelName: qwen-plus
 *       baseUrl: https://dashscope.aliyuncs.com/compatible-mode/v1
 *       apiKey: ${DASHSCOPE_API_KEY}
 *       maxTokens: 4096
 *       temperature: 0.7
 *       tier: TIER_2
 *       costPer1kInput: 0.002
 *       costPer1kOutput: 0.006
 *     qwen-turbo:
 *       modelName: qwen-turbo
 *       ...
 * </pre>
 *
 * <p>配置加载通过 {@link org.springframework.boot.context.properties.bind.Binder} 在 {@link ModelRegistry} 中完成。</p>
 */
@Data
@ConfigurationProperties("agentcraft.models")
public class ModelConfig {

    /** 模型名称（如 qwen-plus、gpt-4、llama3-8b） */
    private String modelName;

    /** 模型服务端点（支持 vLLM / Ollama / 云端 OpenAI 兼容接口） */
    private String baseUrl;

    /** API Key（本地模型可填空或使用占位符） */
    private String apiKey;

    /** 最大生成 Token 数 */
    private Integer maxTokens = 4096;

    /** 采样温度 */
    private Double temperature = 0.7;

    /** 模型分层等级 */
    private ModelTier tier = ModelTier.TIER_2;

    /** 输入单价（每千 Token，单位：元） */
    private BigDecimal costPer1kInput = BigDecimal.ZERO;

    /** 输出单价（每千 Token，单位：元） */
    private BigDecimal costPer1kOutput = BigDecimal.ZERO;

    /** LoRA 适配器路径（可选，仅 vLLM 支持） */
    private String loraAdapter;

    /** 是否启用流式输出 */
    private Boolean streamingEnabled = true;

    /** 模型超时时间（秒） */
    private Integer timeoutSeconds = 60;

    /** 健康检查 URL 路径（默认 /v1/models） */
    private String healthCheckPath = "/v1/models";

    /** 模型提供商类型：cloud / vllm / ollama / local */
    private String providerType = "cloud";

    /**
     * 是否为本地私有化模型
     */
    public boolean isLocal() {
        return providerType != null &&
                (providerType.equalsIgnoreCase("vllm")
                        || providerType.equalsIgnoreCase("ollama")
                        || providerType.equalsIgnoreCase("local"));
    }

    /**
     * 生成缓存键（用于 ChatModel 实例缓存）
     */
    public String buildCacheKey() {
        return modelName + "@" + baseUrl + ":" + temperature + ":" + loraAdapter;
    }
}

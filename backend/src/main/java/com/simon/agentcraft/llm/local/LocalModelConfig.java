package com.simon.agentcraft.llm.local;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 本地模型配置类
 *
 * <p>从 application.yml 读取 local-model.* 配置项，管理私有化模型一体机参数。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "local-model")
public class LocalModelConfig {

    /** 是否启用本地模型支持 */
    private boolean enabled = false;

    /** 默认 vLLM/Ollama baseUrl */
    private String defaultBaseUrl = "http://localhost:8000/v1";

    /** TEI Embedding 服务地址 */
    private String teiBaseUrl = "http://localhost:8080";

    /** 本地模型默认超时（秒） */
    private int timeoutSeconds = 120;

    /** 健康检查 ping 超时（秒） */
    private int healthPingTimeoutSeconds = 5;

    /** 预配置模型列表 */
    private List<ModelEntry> models = new ArrayList<>();

    @Data
    public static class ModelEntry {
        /** 模型显示名称 */
        private String name;
        /** 模型 ID（如 qwen2.5:7b, Llama-3.1-8B-Instruct） */
        private String modelId;
        /** provider 类型：vllm / ollama / local */
        private String provider;
        /** 自定义 baseUrl，为空时使用默认 */
        private String baseUrl;
        /** 温度 */
        private Double temperature = 0.7;
        /** 最大上下文长度 */
        private Integer maxTokens = 8192;
        /** 是否启用 */
        private boolean enabled = true;
    }
}

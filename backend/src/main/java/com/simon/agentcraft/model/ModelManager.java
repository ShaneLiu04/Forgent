package com.simon.agentcraft.model;

import com.simon.agentcraft.llm.resilience.ResilientChatModel;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.timelimiter.TimeLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;

/**
 * 模型管理器
 *
 * <p>管理所有模型实例的生命周期，包括创建、缓存、热重载与 LoRA 适配器加载。</p>
 *
 * <p>与 {@link com.simon.agentcraft.config.AiConfigHolder} 集成：</p>
 * <ul>
 *   <li>当配置变化时自动刷新模型缓存</li>
 *   <li>共享韧性组件（熔断、限流、隔离、超时）</li>
 *   <li>支持按 {@link ModelConfig} 动态构建 ChatModel</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ModelManager {

    private final ModelRegistry modelRegistry;
    private final RestTemplate restTemplate;

    // 韧性组件（与 AiConfigHolder 共享同一套）
    private final CircuitBreaker circuitBreaker;
    private final RateLimiter rateLimiter;
    private final Bulkhead bulkhead;
    private final TimeLimiter timeLimiter;
    private final ScheduledExecutorService timeLimiterScheduler;

    /** ChatModel 实例缓存：key = cacheKey (modelName@baseUrl:temperature:lora) */
    private final ConcurrentHashMap<String, ChatModel> modelCache = new ConcurrentHashMap<>();

    /** LoRA 适配器加载状态：key = baseModel:loraPath */
    private final ConcurrentHashMap<String, Boolean> loraLoadStatus = new ConcurrentHashMap<>();

    /**
     * 根据模型配置获取 ChatModel 实例（带缓存）
     *
     * @param config 模型配置
     * @return Spring AI ChatModel（已包装韧性组件）
     */
    public ChatModel getChatModel(ModelConfig config) {
        if (config == null) {
            log.warn("[ModelManager] 配置为空，无法构建 ChatModel");
            return null;
        }
        String cacheKey = config.buildCacheKey();
        return modelCache.computeIfAbsent(cacheKey, k -> buildModel(config));
    }

    /**
     * 热重载指定模型（清除缓存，下次调用时重建）
     *
     * @param modelName 模型名称
     */
    public void reloadModel(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            return;
        }
        // 清除所有匹配该模型名称的缓存
        int removed = 0;
        for (String key : modelCache.keySet()) {
            if (key.startsWith(modelName + "@")) {
                modelCache.remove(key);
                removed++;
            }
        }
        log.info("[ModelManager] 模型已热重载: modelName={} 清除缓存 {} 项", modelName, removed);
    }

    /**
     * 加载 LoRA 适配器（vLLM 专用）
     *
     * @param baseModel 基础模型名称
     * @param loraPath  LoRA 适配器路径或 HuggingFace 模型 ID
     */
    public void loadLoraAdapter(String baseModel, String loraPath) {
        if (baseModel == null || loraPath == null || baseModel.isBlank() || loraPath.isBlank()) {
            log.warn("[ModelManager] LoRA 参数无效，跳过加载");
            return;
        }
        String statusKey = baseModel + ":" + loraPath;

        ModelConfig config = modelRegistry.getModel(baseModel);
        if (config == null) {
            log.warn("[ModelManager] 未找到基础模型: {}，无法加载 LoRA", baseModel);
            return;
        }
        if (!config.isLocal()) {
            log.warn("[ModelManager] 非本地模型不支持 LoRA: {}", baseModel);
            return;
        }

        try {
            // vLLM 加载 LoRA 适配器 API
            String loadUrl = config.getBaseUrl() + "/v1/load_lora_adapter";
            Map<String, String> requestBody = Map.of(
                    "lora_name", loraPath,
                    "lora_path", loraPath
            );
            restTemplate.postForEntity(loadUrl, requestBody, String.class);
            loraLoadStatus.put(statusKey, true);
            log.info("[ModelManager] LoRA 适配器加载成功: baseModel={} loraPath={}", baseModel, loraPath);
        } catch (Exception e) {
            loraLoadStatus.put(statusKey, false);
            log.error("[ModelManager] LoRA 适配器加载失败: baseModel={} loraPath={}", baseModel, loraPath, e);
        }
    }

    /**
     * 检查 LoRA 适配器是否已加载
     */
    public boolean isLoraLoaded(String baseModel, String loraPath) {
        return Boolean.TRUE.equals(loraLoadStatus.get(baseModel + ":" + loraPath));
    }

    /**
     * 清除所有模型缓存
     */
    public void clearCache() {
        modelCache.clear();
        log.info("[ModelManager] 模型缓存已清空");
    }

    /**
     * 获取缓存统计
     */
    public Map<String, Integer> getCacheStats() {
        return Map.of(
                "cacheSize", modelCache.size(),
                "loraLoaded", (int) loraLoadStatus.values().stream().filter(Boolean::booleanValue).count()
        );
    }

    // ==================== 私有构建方法 ====================

    /**
     * 构建 ChatModel 实例
     */
    private ChatModel buildModel(ModelConfig config) {
        try {
            String model = config.getModelName();
            String baseUrl = config.getBaseUrl();
            String apiKey = config.getApiKey();
            double temperature = config.getTemperature() != null ? config.getTemperature() : 0.7;
            int maxTokens = config.getMaxTokens() != null ? config.getMaxTokens() : 4096;
            int timeout = config.getTimeoutSeconds() != null ? config.getTimeoutSeconds() : 60;

            if (baseUrl == null || baseUrl.isBlank()) {
                log.error("[ModelManager] 模型 {} 缺少 baseUrl", model);
                return null;
            }

            Duration timeoutDuration = Duration.ofSeconds(Math.max(timeout, 5));
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(timeoutDuration);
            requestFactory.setReadTimeout(timeoutDuration);

            org.springframework.web.client.RestClient.Builder restClientBuilder =
                    org.springframework.web.client.RestClient.builder()
                            .requestFactory(requestFactory);

            OpenAiApi api = OpenAiApi.builder()
                    .baseUrl(baseUrl)
                    .apiKey(apiKey != null && !apiKey.isBlank() ? apiKey : "not-needed")
                    .restClientBuilder(restClientBuilder)
                    .build();

            ChatModel rawModel = OpenAiChatModel.builder()
                    .openAiApi(api)
                    .defaultOptions(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature(temperature)
                            .maxTokens(maxTokens)
                            .build())
                    .build();

            // 包装韧性组件
            ChatModel resilientModel = new ResilientChatModel(
                    rawModel, circuitBreaker, rateLimiter, bulkhead, timeLimiter, timeLimiterScheduler);

            log.info("[ModelManager] 模型构建成功: model={} baseUrl={} temperature={} maxTokens={}",
                    model, baseUrl, temperature, maxTokens);
            return resilientModel;

        } catch (Exception e) {
            log.error("[ModelManager] 模型构建失败: modelName={}", config.getModelName(), e);
            return null;
        }
    }
}

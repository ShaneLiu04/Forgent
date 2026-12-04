package com.simon.agentcraft.config;

import com.simon.agentcraft.llm.resilience.ResilientChatModel;
import com.simon.agentcraft.model.ModelConfig;
import com.simon.agentcraft.model.ModelManager;
import com.simon.agentcraft.model.ModelRegistry;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.timelimiter.TimeLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicReference;

/**
 * AI 运行时配置持有者
 *
 * <p>持有所有 RAG/LLM 参数的内存快照（ConcurrentHashMap），
 * 以及当前活跃的 LLM 模型实例（AtomicReference）。
 *
 * <p>配置变更时由 AiConfigService 调用 atomicUpdate()，
 * 先原子替换配置快照，再原子替换模型引用，无需重启 Spring；正在进行的 SSE 请求持有旧引用，自然完成后丢弃。
 *
 * <p>Spring AI 的 {@code ChatModel} 同时支持同步调用（{@code call()}）
 * 和流式调用（{@code stream()}），无需分别管理两个模型引用。
 *
 * <p>A/B 实验支持：新增按 variant 获取模型实例的能力。
 * 当 variant 指定了 modelName 或 temperature 时，会按组合键缓存独立 ChatModel；
 * 未指定时回退到默认模型，避免重复创建实例。
 */
@Slf4j
@Component
public class AiConfigHolder {

    /** 运行时配置快照，使用不可变副本保证读取时的一致性 */
    private volatile Map<String, String> configSnapshot = Map.of();

    /**
     * 当前活跃的对话模型（热替换）
     * Spring AI ChatModel 既支持同步 call() 也支持响应式 stream()，一个实例两用。
     */
    private final AtomicReference<ChatModel> activeModel;

    /** 来自 application.yml，用于重建模型时提供连接信息 */
    @Value("${llm.base-url:}")
    private String baseUrl;

    @Value("${llm.api-key:}")
    private String apiKey;

    /** 来自 application.yml，本地模型默认 baseUrl */
    @Value("${llm.local-base-url:}")
    private String localBaseUrl;

    private final CircuitBreaker circuitBreaker;
    private final RateLimiter rateLimiter;
    private final Bulkhead bulkhead;
    private final TimeLimiter timeLimiter;
    private final ScheduledExecutorService timeLimiterScheduler;

    /** A/B 实验 variant 到 ChatModel 的缓存 */
    private final ConcurrentHashMap<String, ChatModel> variantModelCache = new ConcurrentHashMap<>();

    /** 本地模型缓存：key = modelName@baseUrl，避免重复创建 */
    private final ConcurrentHashMap<String, ChatModel> localModelCache = new ConcurrentHashMap<>();

    /** 模型注册中心（可选，用于分层模型策略） */
    @Autowired
    private ModelRegistry modelRegistry;

    /** 模型管理器（可选，用于分层模型策略） */
    @Autowired
    private ModelManager modelManager;

    /** 线程级模型选择上下文（分层模型策略临时覆盖） */
    private static final ThreadLocal<ModelConfig> threadLocalModel = new ThreadLocal<>();

    /**
     * 构造器注入 Spring AI 自动配置的初始 ChatModel Bean。
     * 之后由 AiConfigInitializer 从数据库读取配置后调用 refreshLlmModel() 替换。
     */
    public AiConfigHolder(ChatModel chatModel,
                          @Qualifier("llmCircuitBreaker") CircuitBreaker circuitBreaker,
                          @Qualifier("llmRateLimiter") RateLimiter rateLimiter,
                          @Qualifier("llmBulkhead") Bulkhead bulkhead,
                          @Qualifier("llmTimeLimiter") TimeLimiter timeLimiter,
                          @Qualifier("llmTimeLimiterScheduler") ScheduledExecutorService timeLimiterScheduler) {
        this.circuitBreaker = circuitBreaker;
        this.rateLimiter = rateLimiter;
        this.bulkhead = bulkhead;
        this.timeLimiter = timeLimiter;
        this.timeLimiterScheduler = timeLimiterScheduler;
        this.activeModel = new AtomicReference<>(wrapWithResilience(chatModel));
    }

    // ======================== 读取方法 ========================

    /**
     * 读取 int 配置，缺失或格式错误时使用默认值并记录告警。
     */
    public int getInt(String key) { return getInt(key, 0); }

    public int getInt(String key, int fallback) {
        String val = configSnapshot.get(key);
        if (val == null || val.trim().isEmpty()) {
            log.warn("[AiConfigHolder] 配置缺失，使用默认值: key={}, default={}", key, fallback);
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            log.warn("[AiConfigHolder] 配置格式错误，使用默认值: key={}, value={}, default={}", key, val, fallback);
            return fallback;
        }
    }

    /**
     * 读取 float 配置，缺失或格式错误时使用默认值。
     */
    public float getFloat(String key) { return getFloat(key, 0.0f); }

    public float getFloat(String key, float fallback) {
        String val = configSnapshot.get(key);
        if (val == null || val.trim().isEmpty()) {
            log.warn("[AiConfigHolder] 配置缺失，使用默认值: key={}, default={}", key, fallback);
            return fallback;
        }
        try {
            return Float.parseFloat(val.trim());
        } catch (NumberFormatException e) {
            log.warn("[AiConfigHolder] 配置格式错误，使用默认值: key={}, value={}, default={}", key, val, fallback);
            return fallback;
        }
    }

    /**
     * 读取 string 配置，缺失时使用默认值。
     */
    public String getString(String key) { return getString(key, ""); }

    public String getString(String key, String fallback) {
        String val = configSnapshot.get(key);
        return (val != null && !val.trim().isEmpty()) ? val.trim() : fallback;
    }

    public String safeGetString(String key, String fallback) {
        return getString(key, fallback);
    }

    public boolean getBoolean(String key, boolean fallback) {
        String val = configSnapshot.get(key);
        if (val == null || val.trim().isEmpty()) return fallback;
        return Boolean.parseBoolean(val.trim().toLowerCase());
    }

    /** 获取当前活跃的对话模型（支持同步调用和流式调用） */
    public ChatModel getChatModel() {
        // 优先使用分层模型策略选中的模型（线程级上下文）
        ModelConfig selected = threadLocalModel.get();
        if (selected != null && modelManager != null) {
            ChatModel model = modelManager.getChatModel(selected);
            if (model != null) {
                return model;
            }
        }
        return activeModel.get();
    }

    /**
     * 设置线程级模型选择上下文（分层模型策略使用）
     *
     * @param config 选中的模型配置
     */
    public void setThreadLocalModel(ModelConfig config) {
        threadLocalModel.set(config);
        if (config != null) {
            log.debug("[AiConfigHolder] 线程级模型上下文已设置: modelName={}", config.getModelName());
        }
    }

    public ModelConfig getThreadLocalModel() {
        return threadLocalModel.get();
    }

    /** 供跨线程池传递模型选择使用（如 Swarm 步骤线程） */
    public static ModelConfig currentThreadLocalModel() {
        return threadLocalModel.get();
    }

    public static void setCurrentThreadLocalModel(ModelConfig config) {
        if (config == null) {
            threadLocalModel.remove();
        } else {
            threadLocalModel.set(config);
        }
    }

    /**
     * 清除线程级模型选择上下文
     */
    public void clearThreadLocalModel() {
        ModelConfig config = threadLocalModel.get();
        threadLocalModel.remove();
        if (config != null) {
            log.debug("[AiConfigHolder] 线程级模型上下文已清除: modelName={}", config.getModelName());
        }
    }

    /**
     * 根据 A/B 实验 variant 获取对应 ChatModel。
     * 若 variant 未指定模型名称与温度，则返回默认模型；否则按组合键缓存并复用。
     *
     * @param variant A/B 实验分组，至少包含 modelName 与 temperature
     * @return 对应 ChatModel 实例
     */
    public ChatModel getModelByVariant(com.simon.agentcraft.abtest.entity.AbExperimentVariant variant) {
        if (variant == null) {
            return activeModel.get();
        }
        String modelName = variant.getModelName();
        Double temperature = variant.getTemperature();
        if ((modelName == null || modelName.isBlank()) && (temperature == null)) {
            return activeModel.get();
        }

        String effectiveModel = (modelName != null && !modelName.isBlank()) ? modelName : getString("llm.model", "qwen-plus");
        double effectiveTemp = temperature != null ? temperature : getFloat("llm.chat_temperature", 0.7f);
        String cacheKey = effectiveModel + ":" + effectiveTemp;

        return variantModelCache.computeIfAbsent(cacheKey, k -> buildModel(effectiveModel, effectiveTemp));
    }

    /**
     * 按指定模型与温度构建 ChatModel，并包装韧性组件。
     * 支持云端模型与本地私有化模型（vLLM / Ollama / LOCAL）。
     */
    private ChatModel buildModel(String model, double temperature) {
        AiModelProviderType providerType = resolveProviderType();
        String resolvedBaseUrl = resolveBaseUrl();
        String resolvedApiKey = resolveApiKey();
        int timeout = getInt("llm.timeout_seconds", 60);

        if (providerType.isLocal()) {
            return buildLocalModelInternal(model, temperature, resolvedBaseUrl, resolvedApiKey, timeout);
        }

        if (resolvedApiKey == null || resolvedApiKey.isEmpty()) {
            log.warn("[AiConfigHolder] API Key 为空，无法为 variant 创建模型 {}，回退到默认模型", model);
            return activeModel.get();
        }
        return buildOpenAiModel(model, temperature, resolvedBaseUrl, resolvedApiKey, timeout);
    }

    private ChatModel buildLocalModel(String variantKey) {
        // variantKey 格式: modelName@baseUrl 或仅 modelName
        String modelName;
        String baseUrl;
        if (variantKey.contains("@")) {
            int idx = variantKey.indexOf("@");
            modelName = variantKey.substring(0, idx);
            baseUrl = variantKey.substring(idx + 1);
        } else {
            modelName = variantKey;
            baseUrl = resolveLocalBaseUrl();
        }
        int timeout = getInt("llm.timeout_seconds", 120);
        return buildLocalModelInternal(modelName, 0.7, baseUrl, "not-needed", timeout);
    }

    private ChatModel buildLocalModelInternal(String model, double temperature, String baseUrl, String apiKey, int timeout) {
        try {
            Duration timeoutDuration = Duration.ofSeconds(Math.max(timeout, 5));
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(timeoutDuration);
            requestFactory.setReadTimeout(timeoutDuration);
            RestClient.Builder restClientBuilder = RestClient.builder()
                    .requestFactory(requestFactory);

            OpenAiApi api = OpenAiApi.builder()
                    .baseUrl(baseUrl)
                    .apiKey(apiKey != null && !apiKey.isEmpty() ? apiKey : "local")
                    .restClientBuilder(restClientBuilder)
                    .build();
            OpenAiChatModel newModel = OpenAiChatModel.builder()
                    .openAiApi(api)
                    .defaultOptions(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature(temperature)
                            .build())
                    .build();

            log.info("[AiConfigHolder] 创建本地模型: model={} baseUrl={} temperature={}", model, baseUrl, temperature);
            return wrapWithResilience(newModel);
        } catch (Exception e) {
            log.error("[AiConfigHolder] 本地模型创建失败，回退到默认模型", e);
            return activeModel.get();
        }
    }

    private ChatModel buildOpenAiModel(String model, double temperature, String baseUrl, String apiKey, int timeout) {
        try {
            Duration timeoutDuration = Duration.ofSeconds(Math.max(timeout, 5));
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(timeoutDuration);
            requestFactory.setReadTimeout(timeoutDuration);
            RestClient.Builder restClientBuilder = RestClient.builder()
                    .requestFactory(requestFactory);

            OpenAiApi api = OpenAiApi.builder()
                    .baseUrl(baseUrl)
                    .apiKey(apiKey)
                    .restClientBuilder(restClientBuilder)
                    .build();
            OpenAiChatModel newModel = OpenAiChatModel.builder()
                    .openAiApi(api)
                    .defaultOptions(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature(temperature)
                            .build())
                    .build();

            log.info("[AiConfigHolder] 创建 variant 模型: model={} temperature={}", model, temperature);
            return wrapWithResilience(newModel);
        } catch (Exception e) {
            log.error("[AiConfigHolder] variant 模型创建失败，回退到默认模型", e);
            return activeModel.get();
        }
    }

    /**
     * 清除 variant 模型缓存，通常在全局配置热更新后调用，避免旧模型实例长期存活。
     */
    public void clearVariantModelCache() {
        variantModelCache.clear();
        log.info("[AiConfigHolder] variant 模型缓存已清空");
    }

    /**
     * 获取本地私有化 ChatModel（vLLM / Ollama / LOCAL）
     *
     * @param variantKey 模型标识键，如 "qwen2.5:7b@http://localhost:11434/v1"
     * @return 对应本地 ChatModel 实例，若未配置则回退到默认模型
     */
    public ChatModel getLocalChatModel(String variantKey) {
        if (variantKey == null || variantKey.isBlank()) {
            return activeModel.get();
        }
        return localModelCache.computeIfAbsent(variantKey, this::buildLocalModel);
    }

    /**
     * 清除本地模型缓存，通常在本地模型配置变更后调用。
     */
    public void clearLocalModelCache() {
        localModelCache.clear();
        log.info("[AiConfigHolder] 本地模型缓存已清空");
    }

    // ======================== 写入方法 ========================

    /**
     * 原子替换配置快照。
     * 调用方在更新数据库后调用此方法，保证所有读取方看到一致的配置集合。
     */
    public void atomicUpdate(Map<String, String> params) {
        this.configSnapshot = Map.copyOf(params);
        log.info("[AiConfigHolder] 配置快照已原子更新，共 {} 项", params.size());
    }

    /**
     * 兼容旧版批量更新接口，行为改为原子快照替换。
     */
    public void updateBatch(Map<String, String> params) {
        ConcurrentHashMap<String, String> merged = new ConcurrentHashMap<>(configSnapshot);
        merged.putAll(params);
        this.configSnapshot = Map.copyOf(merged);
        log.info("[AiConfigHolder] 配置批量更新，变动 {} 项", params.size());
    }

    /**
     * 刷新所有配置（无参数版本）。
     * 当 Nacos 不可用时回退到当前配置快照（通常由数据库初始化加载）。
     * 调用此方法重建模型并清空缓存。
     */
    public void refreshAll() {
        refreshLlmModel();
        clearVariantModelCache();
        clearLocalModelCache();
        // 同步刷新模型注册表（分层模型策略）
        if (modelRegistry != null) {
            modelRegistry.refresh();
        }
        log.info("[AiConfigHolder] 全部配置已刷新（使用当前快照）");
    }

    /**
     * 从 Nacos 配置刷新所有配置。
     * 将嵌套 YAML 配置扁平化后原子更新，重建模型并清空缓存。
     *
     * @param nacosConfigMap Nacos 解析后的 YAML 配置 Map
     */
    public void refreshAll(Map<String, Object> nacosConfigMap) {
        if (nacosConfigMap != null && !nacosConfigMap.isEmpty()) {
            Map<String, String> flatConfig = flattenConfigMap(nacosConfigMap, "");
            atomicUpdate(flatConfig);
            refreshLlmModel();
            clearVariantModelCache();
            clearLocalModelCache();
            // 同步刷新模型注册表（分层模型策略）
            if (modelRegistry != null) {
                modelRegistry.refresh();
            }
            log.info("[AiConfigHolder] 已从 Nacos 配置刷新全部配置，共 {} 项", flatConfig.size());
        } else {
            log.warn("[AiConfigHolder] Nacos 配置为空，回退到当前快照");
            refreshAll();
        }
    }

    /**
     * 将嵌套配置 Map 扁平化为点分键格式（如 llm.model → qwen-plus）
     */
    @SuppressWarnings("unchecked")
    private Map<String, String> flattenConfigMap(Map<String, Object> nestedMap, String prefix) {
        Map<String, String> flatMap = new ConcurrentHashMap<>();
        for (Map.Entry<String, Object> entry : nestedMap.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue() instanceof Map) {
                flatMap.putAll(flattenConfigMap((Map<String, Object>) entry.getValue(), key));
            } else {
                flatMap.put(key, entry.getValue() != null ? entry.getValue().toString() : "");
            }
        }
        return flatMap;
    }

    /**
     * 用当前快照中的 llm.* 参数重建模型实例，原子替换。
     * 若重建失败则保持原实例不变，并抛出异常供上层感知。
     * 支持根据 providerType 自动切换云端模型与本地私有化模型。
     */
    public void refreshLlmModel() {
        AiModelProviderType providerType = resolveProviderType();
        String model = getString("llm.model", "qwen-plus");
        float chatTemp = getFloat("llm.chat_temperature", 0.7f);
        int timeout = getInt("llm.timeout_seconds", 60);
        String resolvedBaseUrl = resolveBaseUrl();
        String resolvedApiKey = resolveApiKey();

        if (providerType.isLocal()) {
            try {
                ChatModel localModel = buildLocalModelInternal(model, chatTemp, resolvedBaseUrl,
                        resolvedApiKey != null ? resolvedApiKey : "local", timeout);
                activeModel.set(wrapWithResilience(localModel));
                // 清除分层模型缓存（配置变化时重建）
                if (modelManager != null) {
                    modelManager.clearCache();
                }
                log.info("[AiConfigHolder] 本地模型已热切换: model={} baseUrl={} providerType={}",
                        model, resolvedBaseUrl, providerType);
                return;
            } catch (Exception e) {
                log.error("[AiConfigHolder] 本地模型重建失败，保持原实例不变", e);
                throw new IllegalStateException("本地模型重建失败: " + e.getMessage(), e);
            }
        }

        if (resolvedApiKey == null || resolvedApiKey.isEmpty()) {
            log.warn("[AiConfigHolder] API Key 为空，跳过模型重建，保留当前实例；" +
                    "请在 AI 配置中心设置 llm.api_key 或通过 BAILIAN_API_KEY 环境变量注入");
            return;
        }

        try {
            Duration timeoutDuration = Duration.ofSeconds(Math.max(timeout, 5));
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(timeoutDuration);
            requestFactory.setReadTimeout(timeoutDuration);
            RestClient.Builder restClientBuilder = RestClient.builder()
                    .requestFactory(requestFactory);

            OpenAiApi api = OpenAiApi.builder()
                    .baseUrl(resolvedBaseUrl)
                    .apiKey(resolvedApiKey)
                    .restClientBuilder(restClientBuilder)
                    .build();
            OpenAiChatModel newModel = OpenAiChatModel.builder()
                    .openAiApi(api)
                    .defaultOptions(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature((double) chatTemp)
                            .build())
                    .build();

            activeModel.set(wrapWithResilience(newModel));

            log.info("[AiConfigHolder] 模型已热切换: model={} baseUrl={} chatTemp={} timeout={}s",
                    model, resolvedBaseUrl, chatTemp, timeout);
        } catch (Exception e) {
            log.error("[AiConfigHolder] 模型重建失败，保持原实例不变", e);
            throw new IllegalStateException("模型重建失败: " + e.getMessage(), e);
        } finally {
            // 清除分层模型缓存（配置变化时重建）
            if (modelManager != null) {
                modelManager.clearCache();
            }
        }
    }

    /** 从配置中心或 application.yml 回退读取连接信息 */
    private String resolveBaseUrl() {
        AiModelProviderType providerType = resolveProviderType();
        if (providerType.isLocal()) {
            return resolveLocalBaseUrl();
        }
        String v = configSnapshot.get("llm.base_url");
        return (v != null && !v.trim().isEmpty()) ? v.trim() : baseUrl;
    }

    private String resolveApiKey() {
        AiModelProviderType providerType = resolveProviderType();
        if (providerType.isLocal()) {
            // 本地模型 API Key 可为空，返回一个占位符避免 NPE
            String v = configSnapshot.get("llm.api_key");
            if (v != null && !v.trim().isEmpty() && !"${ENV_NOT_SET}".equals(v.trim())) {
                return v.trim();
            }
            return "local";
        }
        String v = configSnapshot.get("llm.api_key");
        if (v != null && !v.trim().isEmpty() && !"${ENV_NOT_SET}".equals(v.trim())) {
            return v.trim();
        }
        return apiKey;
    }

    private AiModelProviderType resolveProviderType() {
        String v = configSnapshot.get("llm.provider_type");
        if (v != null && !v.trim().isEmpty()) {
            return AiModelProviderType.fromString(v.trim());
        }
        // 如果 baseUrl 包含 localhost/127.0.0.1 且未设置 providerType，自动推断为本地模型
        String url = configSnapshot.get("llm.base_url");
        if (url != null && (url.contains("localhost") || url.contains("127.0.0.1") || url.contains("::1"))) {
            return AiModelProviderType.LOCAL;
        }
        return AiModelProviderType.CLOUD;
    }

    private String resolveLocalBaseUrl() {
        String v = configSnapshot.get("llm.local_base_url");
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        v = configSnapshot.get("llm.base_url");
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        return localBaseUrl != null && !localBaseUrl.isEmpty() ? localBaseUrl : "http://localhost:8000/v1";
    }

    /**
     * 用 Resilience4j 包装原始 ChatModel，为所有 LLM 调用增加熔断、限流、隔离与超时保护。
     */
    private ChatModel wrapWithResilience(ChatModel rawModel) {
        // 重复包装会让一次调用叠加两层熔断/限流/超时，计数翻倍
        if (rawModel instanceof ResilientChatModel) {
            return rawModel;
        }
        return new ResilientChatModel(rawModel, circuitBreaker, rateLimiter, bulkhead, timeLimiter, timeLimiterScheduler);
    }
}

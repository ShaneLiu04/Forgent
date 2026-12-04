package com.simon.agentcraft.llm.local;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 本地模型管理器
 *
 * <p>管理私有化模型生命周期（vLLM / Ollama / TGI），提供健康检查、可用模型列表和模型预加载能力。</p>
 *
 * <p>线程池使用有界队列，拒绝策略 CallerRunsPolicy，避免无界线程增长。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalModelManager {

    private final LocalModelConfig localModelConfig;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 用于异步操作的线程池：固定大小 + 有界队列 */
    private final ExecutorService executor = new ThreadPoolExecutor(
            2, 4, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(100),
            new ThreadFactory() {
                private final AtomicInteger counter = new AtomicInteger(0);
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "local-model-" + counter.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    /**
     * Ping 本地模型服务健康状态
     *
     * @param baseUrl 模型服务地址，如 http://localhost:11434/v1
     * @return true = 健康
     */
    public boolean ping(String baseUrl) {
        String url = resolveUrl(baseUrl);
        int timeout = Math.max(localModelConfig.getHealthPingTimeoutSeconds(), 2);
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(timeout));
            factory.setReadTimeout(Duration.ofSeconds(timeout));
            RestClient client = RestClient.builder()
                    .requestFactory(factory)
                    .build();

            // 优先尝试 /models（OpenAI-compatible），失败则回退到 /api/tags（Ollama）
            try {
                client.get()
                        .uri(url + "/models")
                        .retrieve()
                        .toEntity(String.class);
            } catch (RestClientException e) {
                // Ollama 原生路径
                if (url.contains("11434") || url.contains("ollama")) {
                    client.get()
                            .uri(url.replace("/v1", "") + "/api/tags")
                            .retrieve()
                            .toEntity(String.class);
                } else {
                    throw e;
                }
            }
            log.info("[LocalModelManager] 健康检查通过: {}", url);
            return true;
        } catch (Exception e) {
            log.warn("[LocalModelManager] 健康检查失败: {} — {}", url, e.getMessage());
            return false;
        }
    }

    /**
     * 获取指定 baseUrl 的可用模型列表
     *
     * @param baseUrl 模型服务地址
     * @return 模型名称列表
     */
    public List<String> getAvailableModels(String baseUrl) {
        String url = resolveUrl(baseUrl);
        int timeout = localModelConfig.getTimeoutSeconds();
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(timeout));
            factory.setReadTimeout(Duration.ofSeconds(timeout));
            RestClient client = RestClient.builder()
                    .requestFactory(factory)
                    .build();

            String response = client.get()
                    .uri(url + "/models")
                    .retrieve()
                    .body(String.class);

            if (response == null) {
                return Collections.emptyList();
            }

            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.get("data");
            if (data == null || !data.isArray()) {
                // Ollama 原生格式
                if (url.contains("11434") || url.contains("ollama")) {
                    return parseOllamaTags(response);
                }
                return Collections.emptyList();
            }

            List<String> models = new ArrayList<>();
            for (JsonNode node : data) {
                JsonNode id = node.get("id");
                if (id != null) {
                    models.add(id.asText());
                }
            }
            return models;
        } catch (Exception e) {
            log.warn("[LocalModelManager] 获取模型列表失败: {} — {}", url, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 预加载模型到 GPU 内存（向 vLLM / Ollama 发送加载请求）
     *
     * @param modelName 模型名称
     * @param baseUrl   服务地址
     * @return true = 加载成功或已加载
     */
    public boolean loadModel(String modelName, String baseUrl) {
        String url = resolveUrl(baseUrl);
        try {
            // vLLM 无需显式加载，模型已常驻；Ollama 通过 /api/generate 预热
            if (url.contains("11434") || url.contains("ollama")) {
                SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
                factory.setConnectTimeout(Duration.ofSeconds(10));
                factory.setReadTimeout(Duration.ofSeconds(30));
                RestClient client = RestClient.builder()
                        .requestFactory(factory)
                        .build();

                Map<String, Object> body = Map.of(
                        "model", modelName,
                        "prompt", "hello",
                        "options", Map.of("num_predict", 1)
                );
                client.post()
                        .uri(url.replace("/v1", "") + "/api/generate")
                        .body(body)
                        .retrieve()
                        .toEntity(String.class);
                log.info("[LocalModelManager] Ollama 模型预热成功: {} @ {}", modelName, url);
            } else {
                log.info("[LocalModelManager] vLLM/TGI 模型已常驻，无需预热: {} @ {}", modelName, url);
            }
            return true;
        } catch (Exception e) {
            log.warn("[LocalModelManager] 模型预加载失败: {} @ {} — {}", modelName, url, e.getMessage());
            return false;
        }
    }

    /**
     * 异步 Ping，适用于批量健康检查
     */
    public CompletableFuture<Boolean> pingAsync(String baseUrl) {
        return CompletableFuture.supplyAsync(() -> ping(baseUrl), executor);
    }

    /**
     * 获取所有预配置模型中健康可用的模型
     */
    public List<LocalModelConfig.ModelEntry> getHealthyModels() {
        List<LocalModelConfig.ModelEntry> healthy = new ArrayList<>();
        for (LocalModelConfig.ModelEntry entry : localModelConfig.getModels()) {
            if (!entry.isEnabled()) {
                continue;
            }
            String baseUrl = entry.getBaseUrl() != null ? entry.getBaseUrl() : localModelConfig.getDefaultBaseUrl();
            if (ping(baseUrl)) {
                healthy.add(entry);
            }
        }
        return healthy;
    }

    // ==================== 私有方法 ====================

    private String resolveUrl(String baseUrl) {
        if (baseUrl != null && !baseUrl.trim().isEmpty()) {
            return baseUrl.trim().replaceAll("/+$", "");
        }
        return localModelConfig.getDefaultBaseUrl().trim().replaceAll("/+$", "");
    }

    private List<String> parseOllamaTags(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode models = root.get("models");
            if (models == null || !models.isArray()) {
                return Collections.emptyList();
            }
            List<String> result = new ArrayList<>();
            for (JsonNode model : models) {
                JsonNode name = model.get("name");
                if (name != null) {
                    result.add(name.asText());
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("[LocalModelManager] 解析 Ollama tags 失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }
}

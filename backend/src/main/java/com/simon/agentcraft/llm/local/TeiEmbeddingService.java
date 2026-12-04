package com.simon.agentcraft.llm.local;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * TEI（Text Embeddings Inference）私有化 Embedding 服务
 *
 * <p>通过 HTTP 调用 TEI 的 /embed 接口，将文本转换为向量。兼容 Hugging Face TEI 和
 * 自托管的 Text-Embeddings-Inference 服务。</p>
 *
 * <p>支持批量嵌入，减少网络往返。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeiEmbeddingService {

    private final LocalModelConfig localModelConfig;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 单条文本嵌入
     *
     * @param text 待嵌入文本
     * @return 浮点向量
     */
    public List<Float> embed(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }
        List<List<Float>> batch = embed(List.of(text));
        return batch.isEmpty() ? Collections.emptyList() : batch.get(0);
    }

    /**
     * 批量文本嵌入
     *
     * @param texts 待嵌入文本列表
     * @return 向量列表（与输入顺序一致）
     */
    public List<List<Float>> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }

        String teiUrl = localModelConfig.getTeiBaseUrl().trim().replaceAll("/+$", "");
        int timeout = localModelConfig.getTimeoutSeconds();

        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(Math.max(timeout, 5)));
            factory.setReadTimeout(Duration.ofSeconds(Math.max(timeout, 10)));
            RestClient client = RestClient.builder()
                    .requestFactory(factory)
                    .build();

            Map<String, Object> body = Map.of("inputs", texts);

            String response = client.post()
                    .uri(teiUrl + "/embed")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            if (response == null) {
                log.warn("[TeiEmbeddingService] TEI 返回空响应");
                return Collections.emptyList();
            }

            JsonNode root = objectMapper.readTree(response);
            // TEI 返回格式: [ [0.1, 0.2, ...], [0.3, 0.4, ...] ]
            if (!root.isArray()) {
                log.warn("[TeiEmbeddingService] TEI 响应格式异常: {}", response.substring(0, Math.min(200, response.length())));
                return Collections.emptyList();
            }

            List<List<Float>> embeddings = new ArrayList<>();
            for (JsonNode embeddingNode : root) {
                if (!embeddingNode.isArray()) {
                    continue;
                }
                List<Float> vec = new ArrayList<>();
                for (JsonNode v : embeddingNode) {
                    vec.add(v.floatValue());
                }
                embeddings.add(vec);
            }

            log.debug("[TeiEmbeddingService] 批量嵌入成功: input={}, output={}, url={}",
                    texts.size(), embeddings.size(), teiUrl);
            return embeddings;

        } catch (Exception e) {
            log.error("[TeiEmbeddingService] 嵌入请求失败: url={} — {}", teiUrl, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 检查 TEI 服务是否可用
     */
    public boolean isHealthy() {
        String teiUrl = localModelConfig.getTeiBaseUrl().trim().replaceAll("/+$", "");
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(2));
            factory.setReadTimeout(Duration.ofSeconds(3));
            RestClient client = RestClient.builder()
                    .requestFactory(factory)
                    .build();

            client.get()
                    .uri(teiUrl + "/health")
                    .retrieve()
                    .toEntity(String.class);
            return true;
        } catch (Exception e) {
            log.warn("[TeiEmbeddingService] 健康检查失败: {} — {}", teiUrl, e.getMessage());
            return false;
        }
    }
}

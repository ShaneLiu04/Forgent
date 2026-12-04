package com.simon.agentcraft.multimodal.embedding;

import com.simon.agentcraft.multimodal.config.MultimodalConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 多模态 Embedding 服务（caption-then-embed）。
 *
 * <p>流程：多模态模型（Ollama 上的 llava / qwen-vl 等）把图片描述成文字，
 * 再用系统统一的文本 {@link EmbeddingModel} 向量化描述 + OCR 文本。
 * 图片向量与文本查询向量因此处在同一语义空间，可以用文字检索图片。</p>
 *
 * <p>任何一步失败都抛出 {@link MultimodalEmbeddingException}，绝不返回零向量或随机向量：
 * 伪向量写入索引后会污染检索结果，而且很难被发现。</p>
 */
@Slf4j
@Service
public class MultimodalEmbeddingService {

    private final MultimodalConfig config;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final RestTemplate restTemplate;

    @Autowired
    public MultimodalEmbeddingService(MultimodalConfig config, ObjectProvider<EmbeddingModel> embeddingModelProvider) {
        this(config, embeddingModelProvider, new RestTemplate());
    }

    MultimodalEmbeddingService(MultimodalConfig config,
                               ObjectProvider<EmbeddingModel> embeddingModelProvider,
                               RestTemplate restTemplate) {
        this.config = config;
        this.embeddingModelProvider = embeddingModelProvider;
        this.restTemplate = restTemplate;
    }

    /**
     * 生成纯图片的 embedding 向量
     */
    public List<Float> embedImage(String imageBase64) {
        return embedImageWithText(imageBase64, "");
    }

    /**
     * 生成文本 + 图片联合 embedding：图片描述与辅助文本（如 OCR）拼接后统一向量化
     */
    public List<Float> embedImageWithText(String imageBase64, String text) {
        long start = System.currentTimeMillis();
        String caption = switch (config.getEmbeddingEngine().toUpperCase()) {
            case "OLLAMA" -> captionByOllama(imageBase64, text);
            default -> throw new MultimodalEmbeddingException(
                    "不支持的多模态引擎: " + config.getEmbeddingEngine() + "（当前仅实现 OLLAMA）");
        };
        String material = text == null || text.isBlank() ? caption : caption + "\n" + text;
        List<Float> embedding = embedText(material);
        log.info("[MultimodalEmbeddingService] 图片 embedding 完成，耗时 {}ms，维度 {}",
                System.currentTimeMillis() - start, embedding.size());
        return embedding;
    }

    /**
     * 批量生成图片 embedding
     */
    public List<List<Float>> embedImagesBatch(List<String> imageBase64List) {
        return imageBase64List.stream()
                .map(this::embedImage)
                .toList();
    }

    /**
     * 文本 embedding（与图片向量同一空间），维度必须与多模态 Collection 一致
     */
    public List<Float> embedText(String text) {
        if (text == null || text.isBlank()) {
            throw new MultimodalEmbeddingException("待向量化文本为空");
        }
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (embeddingModel == null) {
            throw new MultimodalEmbeddingException("未配置 EmbeddingModel，无法生成多模态向量");
        }
        float[] raw;
        try {
            raw = embeddingModel.embed(text);
        } catch (Exception e) {
            throw new MultimodalEmbeddingException("文本向量化失败: " + e.getMessage(), e);
        }
        int expected = config.getEmbeddingDimension();
        if (raw.length != expected) {
            throw new MultimodalEmbeddingException("Embedding 维度 " + raw.length
                    + " 与多模态 Collection 维度 " + expected + " 不一致，请调整 multimodal.embedding-dimension");
        }
        List<Float> vector = new ArrayList<>(raw.length);
        for (float v : raw) {
            vector.add(v);
        }
        return vector;
    }

    // ==================== Ollama 图片描述 ====================

    String captionByOllama(String imageBase64, String text) {
        if (imageBase64 == null || imageBase64.isBlank()) {
            throw new MultimodalEmbeddingException("图片内容为空");
        }
        String prompt = text != null && !text.isBlank()
                ? "Describe this image for semantic search. Context: " + text
                : "Describe this image in detail for semantic search.";

        OllamaGenerateRequest request = new OllamaGenerateRequest();
        request.setModel(config.getEmbeddingModelName());
        request.setPrompt(prompt);
        request.setImages(List.of(imageBase64));
        request.setStream(false);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            ResponseEntity<OllamaGenerateResponse> response = restTemplate.exchange(
                    config.getEmbeddingModelUrl() + "/api/generate",
                    HttpMethod.POST,
                    new HttpEntity<>(request, headers),
                    OllamaGenerateResponse.class);
            OllamaGenerateResponse body = response.getBody();
            if (body == null || body.getResponse() == null || body.getResponse().isBlank()) {
                throw new MultimodalEmbeddingException("多模态模型返回空描述");
            }
            return body.getResponse().trim();
        } catch (MultimodalEmbeddingException e) {
            throw e;
        } catch (Exception e) {
            throw new MultimodalEmbeddingException("调用多模态模型失败: " + e.getMessage(), e);
        }
    }

    public static class MultimodalEmbeddingException extends RuntimeException {
        public MultimodalEmbeddingException(String message) {
            super(message);
        }

        public MultimodalEmbeddingException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    // ==================== 内部 DTO ====================

    @lombok.Data
    static class OllamaGenerateRequest {
        private String model;
        private String prompt;
        private List<String> images;
        private boolean stream;
    }

    @lombok.Data
    static class OllamaGenerateResponse {
        private String response;
        private boolean done;
        private String done_reason;
    }
}

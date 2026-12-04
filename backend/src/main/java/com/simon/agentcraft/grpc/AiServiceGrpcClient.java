package com.simon.agentcraft.grpc;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Python AI 子服务 gRPC 客户端
 * 提供向量化、重排序、OCR、安全审查等能力，失败时自动降级到本地实现
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiServiceGrpcClient {

    private final GrpcClientConfig grpcClientConfig;
    private final EmbeddingModel embeddingModel; // 本地 fallback

    @Value("${grpc.ai-service.enabled:false}")
    private boolean grpcEnabled;

    @Value("${grpc.ai-service.host:localhost}")
    private String host;

    @Value("${grpc.ai-service.port:50051}")
    private int port;

    @Value("${grpc.ai-service.deadline-ms:10000}")
    private long deadlineMs;

    @Value("${grpc.ai-service.max-retry:3}")
    private int maxRetryAttempts;

    private AiServiceGrpc.AiServiceBlockingStub blockingStub;
    private CircuitBreaker circuitBreaker;
    private Retry retry;

    @PostConstruct
    public void init() {
        if (!grpcEnabled) {
            log.info("[gRPC AI Client] gRPC AI 服务已禁用，将使用本地实现");
            return;
        }

        this.blockingStub = grpcClientConfig.createBlockingStub(host, port);

        // 配置熔断器
        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .slowCallRateThreshold(80)
                .slowCallDurationThreshold(Duration.ofSeconds(5))
                .permittedNumberOfCallsInHalfOpenState(5)
                .slidingWindowSize(20)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .build();
        this.circuitBreaker = CircuitBreaker.of("ai-service", cbConfig);

        // 配置重试
        RetryConfig retryConfig = RetryConfig.custom()
                .maxAttempts(maxRetryAttempts)
                .waitDuration(Duration.ofMillis(500))
                .retryExceptions(Exception.class)
                .build();
        this.retry = Retry.of("ai-service", retryConfig);

        log.info("[gRPC AI Client] 初始化完成: host={}, port={}, deadlineMs={}", host, port, deadlineMs);
    }

    @PreDestroy
    public void shutdown() {
        if (grpcClientConfig != null) {
            grpcClientConfig.shutdown();
        }
    }

    // ============ Embed（文本向量化） ============

    /**
     * 调用 Python 子服务进行文本向量化，失败时回退到本地 Spring AI EmbeddingModel
     */
    public List<List<Float>> embed(List<String> texts, String model) {
        if (!grpcEnabled || blockingStub == null) {
            log.debug("[gRPC AI Client] Embed 使用本地 Spring AI fallback");
            return localEmbed(texts);
        }

        try {
            return circuitBreaker.executeSupplier(() ->
                    Retry.decorateSupplier(retry, () -> doEmbed(texts, model)).get()
            );
        } catch (Exception e) {
            log.warn("[gRPC AI Client] Embed gRPC 调用失败，降级到本地 Spring AI: {}", e.getMessage());
            return localEmbed(texts);
        }
    }

    private List<List<Float>> doEmbed(List<String> texts, String model) {
        AiServiceProto.EmbedRequest.Builder embedBuilder = AiServiceProto.EmbedRequest.newBuilder()
                .setModel(model != null ? model : "");
        for (String text : texts) {
            embedBuilder.addTexts(text);
        }
        AiServiceProto.EmbedRequest request = embedBuilder.build();

        AiServiceProto.EmbedResponse response = blockingStub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .embed(request);

        List<List<Float>> embeddings = new ArrayList<>();
        for (AiServiceProto.Embedding emb : response.getEmbeddingsList()) {
            embeddings.add(new ArrayList<>(emb.getValuesList()));
        }
        log.info("[gRPC AI Client] Embed 完成: texts={}, dimensions={}", texts.size(), response.getDimensions());
        return embeddings;
    }

    private List<List<Float>> localEmbed(List<String> texts) {
        List<List<Float>> results = new ArrayList<>();
        for (String text : texts) {
            float[] raw = embeddingModel.embed(text);
            List<Float> vec = new ArrayList<>(raw.length);
            for (float f : raw) vec.add(f);
            results.add(vec);
        }
        return results;
    }

    // ============ Rerank（重排序） ============

    /**
     * 调用 Python 子服务进行重排序
     * 失败时抛出异常，由调用方（CrossEncoderReranker）降级到本地 LocalReranker
     */
    public List<Float> rerank(String query, List<String> documents, String model) {
        if (!grpcEnabled || blockingStub == null) {
            throw new IllegalStateException("gRPC Rerank 服务未启用或不可用");
        }

        return circuitBreaker.executeSupplier(() ->
                Retry.decorateSupplier(retry, () -> doRerank(query, documents, model)).get()
        );
    }

    private List<Float> doRerank(String query, List<String> documents, String model) {
        AiServiceProto.RerankRequest.Builder rerankBuilder = AiServiceProto.RerankRequest.newBuilder()
                .setQuery(query)
                .setModel(model != null ? model : "");
        for (String document : documents) {
            rerankBuilder.addDocuments(document);
        }
        AiServiceProto.RerankRequest request = rerankBuilder.build();

        AiServiceProto.RerankResponse response = blockingStub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .rerank(request);

        log.info("[gRPC AI Client] Rerank 完成: docs={}", documents.size());
        return new ArrayList<>(response.getScoresList());
    }

    // ============ OCR（文字识别） ============

    /**
     * 调用 Python 子服务进行 OCR，失败时返回空结果
     */
    public String ocr(byte[] imageBytes, String language) {
        if (!grpcEnabled || blockingStub == null) {
            log.warn("[gRPC AI Client] OCR 服务不可用，未配置本地 fallback");
            return "";
        }

        try {
            return circuitBreaker.executeSupplier(() ->
                    Retry.decorateSupplier(retry, () -> doOcr(imageBytes, language)).get()
            );
        } catch (Exception e) {
            log.warn("[gRPC AI Client] OCR gRPC 调用失败: {}", e.getMessage());
            return "";
        }
    }

    private String doOcr(byte[] imageBytes, String language) {
        AiServiceProto.OcrRequest request = AiServiceProto.OcrRequest.newBuilder()
                .setImageBytes(com.google.protobuf.ByteString.copyFrom(imageBytes))
                .setLanguage(language != null ? language : "chi_sim")
                .build();

        AiServiceProto.OcrResponse response = blockingStub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .ocr(request);

        log.info("[gRPC AI Client] OCR 完成: confidence={}, regions={}",
                response.getConfidence(), response.getRegionsList().size());
        return response.getText();
    }

    // ============ SafetyCheck（安全审查） ============

    /**
     * 调用 Python 子服务进行安全审查，失败时返回本地默认通过结果
     */
    public SafetyCheckResult safetyCheck(String text, String checkType) {
        if (!grpcEnabled || blockingStub == null) {
            log.debug("[gRPC AI Client] SafetyCheck 使用本地 fallback（默认通过）");
            return SafetyCheckResult.safe();
        }

        try {
            return circuitBreaker.executeSupplier(() ->
                    Retry.decorateSupplier(retry, () -> doSafetyCheck(text, checkType)).get()
            );
        } catch (Exception e) {
            log.warn("[gRPC AI Client] SafetyCheck gRPC 调用失败，降级到本地: {}", e.getMessage());
            return SafetyCheckResult.safe();
        }
    }

    private SafetyCheckResult doSafetyCheck(String text, String checkType) {
        AiServiceProto.SafetyCheckRequest request = AiServiceProto.SafetyCheckRequest.newBuilder()
                .setText(text)
                .setCheckType(checkType != null ? checkType : "input")
                .build();

        AiServiceProto.SafetyCheckResponse response = blockingStub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .safetyCheck(request);

        log.info("[gRPC AI Client] SafetyCheck 完成: isSafe={}, riskScore={}",
                response.getIsSafe(), response.getRiskScore());
        return new SafetyCheckResult(
                response.getIsSafe(),
                response.getRiskScore(),
                new ArrayList<>(response.getCategoriesList())
        );
    }

    // ============ 链路追踪：注入 traceparent ============

    private io.grpc.Metadata createTraceMetadata() {
        io.grpc.Metadata metadata = new io.grpc.Metadata();
        // 从 gRPC Context 获取 traceparent 并注入
        io.grpc.Context.Key<String> traceparentKey = io.grpc.Context.key("traceparent");
        String traceparent = traceparentKey.get(io.grpc.Context.current());
        if (traceparent != null) {
            metadata.put(
                    io.grpc.Metadata.Key.of("traceparent", io.grpc.Metadata.ASCII_STRING_MARSHALLER),
                    traceparent
            );
        }
        return metadata;
    }

    // ============ 本地 Fallback 结果 ============

    public record SafetyCheckResult(boolean isSafe, float riskScore, List<String> categories) {
        public static SafetyCheckResult safe() {
            return new SafetyCheckResult(true, 0.0f, List.of());
        }
    }
}

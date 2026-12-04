package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.grpc.AiServiceGrpcClient;
import com.simon.agentcraft.config.MilvusClientPool;
import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.SearchResults;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.dml.SearchParam;
import io.milvus.response.SearchResultsWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * RAG 链路第2步（A路）：向量语义检索
 * 使用 Spring AI EmbeddingModel 将查询向量化，从 Milvus 检索语义相似的知识切片
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorRetriever {

    private final EmbeddingModel embeddingModel;
    private final MilvusClientPool milvusClientPool;
    private final AiServiceGrpcClient aiServiceGrpcClient;

    @Value("${grpc.ai-service.enabled:false}")
    private boolean grpcEnabled;

    @Value("${milvus.collection-name}")
    private String collectionName;

    private static final int DEFAULT_TOP_K = 20;
    // Milvus 表达式中需要转义的字符
    private static final Pattern MILVUS_ESCAPE_PATTERN = Pattern.compile("([\\\\\"'\r\n])");

    public List<RetrievedChunk> retrieve(String query, String categoryFilter, int topK) {
        return retrieve(query, categoryFilter, null, topK);
    }

    public List<RetrievedChunk> retrieve(String query, String categoryFilter, List<Long> kbIds, int topK) {
        try {
            List<Float> queryVector = embed(query);
            String filter = buildFilterExpression(categoryFilter, kbIds);

            SearchParam.Builder builder = SearchParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withMetricType(MetricType.COSINE)
                    .withOutFields(Arrays.asList("id", "content", "category", "content_type",
                            "chapter", "page_number", "knowledge_base_id"))
                    .withTopK(topK)
                    .withVectors(List.of(queryVector))
                    .withVectorFieldName("embedding")
                    .withConsistencyLevel(ConsistencyLevelEnum.BOUNDED)
                    .withParams("{\"ef\": 64}");

            if (filter != null && !filter.isEmpty()) {
                builder.withExpr(filter);
            }

            MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
            try {
                R<SearchResults> response = milvusClient.search(builder.build());

                if (response.getStatus() != R.Status.Success.getCode()) {
                    log.warn("Milvus 向量检索失败: {}", response.getMessage());
                    return new ArrayList<>();
                }

                SearchResultsWrapper wrapper = new SearchResultsWrapper(response.getData().getResults());
                List<RetrievedChunk> results = new ArrayList<>();

                List<SearchResultsWrapper.IDScore> scores = wrapper.getIDScore(0);
                for (SearchResultsWrapper.IDScore score : scores) {
                    int idx = results.size();
                    RetrievedChunk chunk = new RetrievedChunk();
                    chunk.setId(idOf(score));
                    chunk.setScore((float) score.getScore());
                    chunk.setContent(getFieldValue(wrapper, "content", idx));
                    chunk.setCategory(getFieldValue(wrapper, "category", idx));
                    chunk.setContentType(getFieldValue(wrapper, "content_type", idx));
                    chunk.setChapter(getFieldValue(wrapper, "chapter", idx));
                    chunk.setSource(RetrievedChunk.Source.VECTOR);
                    String kbIdStr = getFieldValue(wrapper, "knowledge_base_id", idx);
                    if (kbIdStr != null && !kbIdStr.isEmpty()) {
                        try {
                            chunk.setKnowledgeBaseId(Long.parseLong(kbIdStr));
                        } catch (NumberFormatException e) {
                            log.debug("[VectorRetriever] knowledge_base_id 解析失败: value={}", kbIdStr);
                        }
                    }
                    String pageStr = getFieldValue(wrapper, "page_number", idx);
                    if (pageStr != null && !pageStr.isEmpty()) {
                        try {
                            chunk.setPageNumber(Integer.parseInt(pageStr));
                        } catch (NumberFormatException e) {
                            log.debug("[VectorRetriever] page_number 解析失败: value={}", pageStr);
                        }
                    }
                    results.add(chunk);
                }

                log.info("向量检索完成: query='{}', 命中={}条", query, results.size());
                return results;
            } finally {
                milvusClientPool.returnClient(milvusClient);
            }

        } catch (Exception e) {
            log.error("向量检索异常", e);
            return new ArrayList<>();
        }
    }

    static String buildFilterExpression(String categoryFilter, List<Long> kbIds) {
        List<String> clauses = new ArrayList<>();
        if (categoryFilter != null && !categoryFilter.isEmpty()) {
            clauses.add("category == \"" + escapeMilvusString(categoryFilter) + "\"");
        }
        if (kbIds != null && !kbIds.isEmpty()) {
            String kbClause = kbIds.stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining(",", "knowledge_base_id in [", "]"));
            clauses.add(kbClause);
        }
        return clauses.isEmpty() ? null : String.join(" && ", clauses);
    }

    static String escapeMilvusString(String value) {
        if (value == null) {
            return "";
        }
        return MILVUS_ESCAPE_PATTERN.matcher(value).replaceAll("\\\\$1");
    }

    /**
     * 文本向量化：优先使用 gRPC Python 子服务，失败时回退到 Spring AI EmbeddingModel
     * 失败时快速抛出异常，禁止返回随机向量导致静音失败。
     */
    public List<Float> embed(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("待嵌入文本不能为空");
        }
        if (grpcEnabled && aiServiceGrpcClient != null) {
            try {
                List<List<Float>> grpcEmbeddings = aiServiceGrpcClient.embed(List.of(text), null);
                if (grpcEmbeddings != null && !grpcEmbeddings.isEmpty() && grpcEmbeddings.get(0) != null) {
                    log.info("[VectorRetriever] 使用 gRPC Python 子服务完成向量化");
                    return grpcEmbeddings.get(0);
                }
            } catch (Exception e) {
                log.warn("[VectorRetriever] gRPC 向量化失败，回退到本地 Spring AI: {}", e.getMessage());
            }
        }
        try {
            float[] raw = embeddingModel.embed(text);
            List<Float> floats = new ArrayList<>(raw.length);
            for (float f : raw) floats.add(f);
            return floats;
        } catch (Exception e) {
            log.error("文本向量化失败: {}", e.getMessage());
            throw new VectorEmbeddingException("文本向量化失败，请检查嵌入模型配置与网络", e);
        }
    }

    private String getFieldValue(SearchResultsWrapper wrapper, String fieldName, int index) {
        try {
            List<?> values = wrapper.getFieldData(fieldName, 0);
            if (values != null && index < values.size()) {
                return values.get(index) != null ? values.get(index).toString() : "";
            }
        } catch (Exception e) {
            log.warn("[VectorRetriever] 读取 Milvus 字段失败: fieldName={} index={} error={}",
                    fieldName, index, e.getMessage());
        }
        return "";
    }

    /**
     * 向量嵌入异常
     */
    public static class VectorEmbeddingException extends RuntimeException {
        public VectorEmbeddingException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** 主键可能是 VarChar 或 Int64：VarChar 时 getLongID() 恒为 0，会让所有结果共用同一个 ID */
    static String idOf(SearchResultsWrapper.IDScore score) {
        String strId = score.getStrID();
        if (strId != null && !strId.isEmpty()) {
            return strId;
        }
        return String.valueOf(score.getLongID());
    }
}

package com.simon.agentcraft.claw;

import com.simon.agentcraft.retrieval.ContextCompressor;
import com.simon.agentcraft.service.rag.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * KnowledgeClaw：知识检索爪，封装七步检索链核心算法
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeClaw implements Claw<KnowledgeClaw.KnowledgeInput, KnowledgeClaw.KnowledgeResult> {

    private final VectorRetriever vectorRetriever;
    private final BM25Retriever bm25Retriever;
    private final RRFFusion rrfFusion;
    private final CrossEncoderReranker reranker;
    private final ContextCompressor contextCompressor;

    @Override public String getClawId() { return "knowledge_search"; }
    @Override public String getClawName() { return "知识检索"; }
    @Override public String getClawDescription() { return "从知识库中执行语义检索和关键词检索，支持概念查询、精确查询和混合模式。"; }
    @Override public ClawType getClawType() { return ClawType.BUILT_IN; }
    @Override public String getCapability() { return "knowledge_retrieval"; }

    @Override
    public KnowledgeResult execute(KnowledgeInput input) {
        log.info("[KnowledgeClaw] 执行检索: query='{}' strategy={}", input.getQuery(), input.getStrategy());
        String query = input.getQuery();
        List<Long> kbIds = input.getKbIds();
        int vTop = input.getVectorTopK() != null ? input.getVectorTopK() : 15;
        int bTop = input.getBm25TopK() != null ? input.getBm25TopK() : 15;
        int rrfN = input.getRrfTopN() != null ? input.getRrfTopN() : 15;
        int rTop = input.getRerankTopK() != null ? input.getRerankTopK() : 6;
        int maxTok = input.getMaxTokens() != null ? input.getMaxTokens() : 3000;

        List<RetrievedChunk> vectorResults = Collections.emptyList();
        List<RetrievedChunk> bm25Results = Collections.emptyList();

        switch (input.getStrategy()) {
            case VECTOR -> vectorResults = vectorRetriever.retrieve(query, null, kbIds, vTop);
            case BM25 -> bm25Results = bm25Retriever.retrieve(query, null, kbIds, bTop);
            case HYBRID, CONCEPTUAL, EXACT, TEMPORAL -> {
                vectorResults = vectorRetriever.retrieve(query, null, kbIds, vTop);
                bm25Results = bm25Retriever.retrieve(query, null, kbIds, bTop);
            }
        }

        List<RetrievedChunk> fused = rrfFusion.fuse(vectorResults, bm25Results, rrfN);
        List<RetrievedChunk> reranked = reranker.rerank(query, fused, rTop);
        List<RetrievedChunk> compressed = contextCompressor.compress(reranked, query, maxTok);

        KnowledgeResult result = new KnowledgeResult();
        result.setQuery(query); result.setChunks(compressed); result.setTotalFound(fused.size());
        result.setReturned(compressed.size()); result.setStrategy(input.getStrategy().name());
        result.setVectorCount(vectorResults.size()); result.setBm25Count(bm25Results.size());
        log.info("[KnowledgeClaw] 检索完成: totalFound={} returned={}", result.getTotalFound(), result.getReturned());
        return result;
    }

    @Override public boolean isHealthy() { try { return vectorRetriever != null && bm25Retriever != null; } catch (Exception e) { return false; } }
    @Override public Map<String, Object> getParameterSchema() { return Map.of("query", Map.of("type", "string", "description", "检索查询词"), "strategy", Map.of("type", "string", "description", "VECTOR/BM25/HYBRID")); }

    @Data public static class KnowledgeInput { private String query; private String queryRewrite; private List<Long> kbIds; private RetrievalStrategy strategy = RetrievalStrategy.HYBRID; private Integer vectorTopK; private Integer bm25TopK; private Integer rrfTopN; private Integer rerankTopK; private Integer maxTokens; }
    @Data public static class KnowledgeResult { private String query; private String queryRewrite; private List<RetrievedChunk> chunks; private int totalFound; private int returned; private String strategy; private int vectorCount; private int bm25Count; private boolean fallbackUsed; }
    public enum RetrievalStrategy { VECTOR, BM25, HYBRID, CONCEPTUAL, EXACT, TEMPORAL }
}

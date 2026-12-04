package com.simon.agentcraft.service.rag;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 本地语义重排序器（Bi-Encoder 降级方案）
 *
 * <p>当远程 Cross-Encoder（DashScope gte-rerank）不可用时，使用本地 Embedding 模型
 * 计算查询与候选片段的向量余弦相似度，作为轻量级重排序 fallback。</p>
 *
 * <p>优势：无需额外模型文件，直接复用现有 EmbeddingModel；延迟通常在 50-200ms 内。</p>
 * <p>局限：Bi-Encoder 对精细交互语义弱于 Cross-Encoder，仅作为降级兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalReranker {

    private final EmbeddingModel embeddingModel;

    @Value("${reranker.local.enabled:true}")
    private boolean enabled;

    @Value("${reranker.local.keyword_weight:0.35}")
    private double keywordWeight;

    /**
     * 本地语义重排序
     *
     * @param query      查询文本
     * @param candidates 候选片段
     * @param topK       返回 Top-K
     * @return 重排序后的候选片段
     */
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates, int topK) {
        if (!enabled || candidates == null || candidates.isEmpty()) {
            return candidates == null ? List.of() : candidates;
        }

        int limit = Math.min(topK, candidates.size());
        if (candidates.size() <= 1) {
            return setDefaultScores(candidates);
        }

        try {
            float[] queryVec = normalize(embeddingModel.embed(query));
            List<ScoredChunk> scored = new ArrayList<>(candidates.size());

            for (RetrievedChunk chunk : candidates) {
                String content = chunk.getContent();
                if (content == null || content.isBlank()) {
                    scored.add(new ScoredChunk(chunk, chunk.getScore()));
                    continue;
                }
                float[] chunkVec = normalize(embeddingModel.embed(content));
                double semanticScore = cosineSimilarity(queryVec, chunkVec);
                double keywordScore = computeKeywordScore(query, content);
                double combined = semanticScore * (1 - keywordWeight) + keywordScore * keywordWeight;
                scored.add(new ScoredChunk(chunk, (float) combined));
            }

            scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
            List<RetrievedChunk> result = new ArrayList<>(limit);
            for (int i = 0; i < limit; i++) {
                ScoredChunk sc = scored.get(i);
                sc.chunk().setRerankScore(sc.score());
                result.add(sc.chunk());
            }
            log.info("[LocalReranker] 本地重排序完成: {} 候选 → top-{}", candidates.size(), result.size());
            return result;
        } catch (Exception e) {
            log.warn("[LocalReranker] 本地重排序失败，回退到原始分数: {}", e.getMessage());
            return setDefaultScores(candidates).subList(0, limit);
        }
    }

    private double computeKeywordScore(String query, String content) {
        if (query == null || content == null) {
            return 0.0;
        }
        String queryLower = query.toLowerCase();
        String contentLower = content.toLowerCase();
        String[] tokens = queryLower.split("[\\s，。！？；：、]+");
        if (tokens.length == 0) {
            return 0.0;
        }
        double matched = 0;
        for (String token : tokens) {
            if (token.length() >= 2 && contentLower.contains(token)) {
                matched++;
            }
        }
        return matched / tokens.length;
    }

    private float[] normalize(float[] vector) {
        double norm = 0.0;
        for (float v : vector) {
            norm += v * v;
        }
        double len = Math.sqrt(norm);
        if (len == 0) {
            return vector;
        }
        float[] normalized = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            normalized[i] = (float) (vector[i] / len);
        }
        return normalized;
    }

    private double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return Math.max(0.0, Math.min(1.0, dot));
    }

    private List<RetrievedChunk> setDefaultScores(List<RetrievedChunk> chunks) {
        for (RetrievedChunk chunk : chunks) {
            if (chunk.getRerankScore() == 0f) {
                chunk.setRerankScore(chunk.getScore());
            }
        }
        return chunks;
    }

    private record ScoredChunk(RetrievedChunk chunk, float score) {}
}

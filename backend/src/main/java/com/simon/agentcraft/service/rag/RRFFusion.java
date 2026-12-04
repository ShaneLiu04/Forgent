package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.config.AiConfigHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * RAG 链路第3步：RRF（Reciprocal Rank Fusion）融合
 * 将向量、BM25、图谱多路结果融合去重。
 *
 * <p>RRF 公式：score(d) = Σ 1 / (k + rank(d))，k 由 AI 配置中心 {@code rag.rrf_k_constant} 控制（默认 60）。</p>
 *
 * <p>去重键 = 知识库 ID + 规范化全文的 SHA-256。不同检索路的 chunk ID 含义不同（Milvus 主键 / MySQL 主键 /
 * 图谱节点），不能直接比较；只取前 50 个字符又会把开头相同的不同片段（同一模板、同一标题）误合并。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RRFFusion {

    static final int DEFAULT_K = 60;

    private final AiConfigHolder aiConfigHolder;

    public List<RetrievedChunk> fuse(List<RetrievedChunk> vectorResults,
                                      List<RetrievedChunk> bm25Results,
                                      List<RetrievedChunk> graphResults,
                                      int topN) {
        int k = aiConfigHolder.getInt("rag.rrf_k_constant", DEFAULT_K);
        if (k <= 0) {
            k = DEFAULT_K;
        }
        Map<String, RetrievedChunk> chunkMap = new LinkedHashMap<>();
        Map<String, Double> rrfScores = new HashMap<>();

        accumulate(vectorResults, k, chunkMap, rrfScores);
        accumulate(bm25Results, k, chunkMap, rrfScores);
        accumulate(graphResults, k, chunkMap, rrfScores);

        List<Map.Entry<String, Double>> sorted = new ArrayList<>(rrfScores.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        List<RetrievedChunk> fused = new ArrayList<>();
        for (int i = 0; i < Math.min(sorted.size(), topN); i++) {
            RetrievedChunk chunk = chunkMap.get(sorted.get(i).getKey());
            chunk.setScore((float) (double) sorted.get(i).getValue());
            chunk.setRrfRank(i + 1);
            fused.add(chunk);
        }

        log.info("RRF 融合: 向量路={}, BM25路={}, 图谱路={}, 去重后={}, 输出={}",
                sizeOf(vectorResults), sizeOf(bm25Results), sizeOf(graphResults), chunkMap.size(), fused.size());
        return fused;
    }

    public List<RetrievedChunk> fuse(List<RetrievedChunk> vectorResults,
                                      List<RetrievedChunk> bm25Results,
                                      int topN) {
        return fuse(vectorResults, bm25Results, List.of(), topN);
    }

    private static void accumulate(List<RetrievedChunk> results, int k,
                                   Map<String, RetrievedChunk> chunkMap, Map<String, Double> rrfScores) {
        if (results == null) {
            return;
        }
        for (int rank = 0; rank < results.size(); rank++) {
            RetrievedChunk chunk = results.get(rank);
            if (chunk == null) {
                continue;
            }
            String key = dedupKey(chunk);
            RetrievedChunk existing = chunkMap.putIfAbsent(key, chunk);
            if (existing != null && existing != chunk && existing.getSource() != chunk.getSource()) {
                existing.setSource(RetrievedChunk.Source.HYBRID);
            }
            rrfScores.merge(key, 1.0 / (k + rank + 1), Double::sum);
        }
    }

    static String dedupKey(RetrievedChunk chunk) {
        String content = chunk.getContent();
        if (content == null || content.isBlank()) {
            return "id:" + chunk.getId();
        }
        String normalized = content.strip().replaceAll("\\s+", " ");
        return chunk.getKnowledgeBaseId() + ":" + sha256(normalized);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int sizeOf(List<?> list) {
        return list == null ? 0 : list.size();
    }
}

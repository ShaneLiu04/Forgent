package com.simon.agentcraft.service.rag;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.grpc.AiServiceGrpcClient;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * RAG 链路第4步：Cross-Encoder 重排序
 * 使用阿里云 DashScope gte-rerank 模型对候选集做精细化语义排序
 * 直接 HTTP 调用，无需 Python 微服务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CrossEncoderReranker {

    @Value("${llm.api-key}")
    private String apiKey;

    @Value("${reranker.api-url:https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank}")
    private String rerankApiUrl;

    @Value("${reranker.model:gte-rerank}")
    private String rerankModel;

    @Value("${reranker.remote.enabled:true}")
    private boolean remoteEnabled;

    @Value("${grpc.ai-service.enabled:false}")
    private boolean grpcEnabled;

    private final LocalReranker localReranker;
    private final AiServiceGrpcClient aiServiceGrpcClient;
    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * 对候选集做 Cross-Encoder 重排序
     */
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates, int topK) {
        if (candidates == null || candidates.isEmpty()) return candidates == null ? List.of() : candidates;
        if (candidates.size() <= topK) return setDefaultScores(candidates);

        // 优先尝试 gRPC Python 子服务
        if (grpcEnabled && aiServiceGrpcClient != null) {
            try {
                return callGrpcRerank(query, candidates, topK);
            } catch (Exception e) {
                log.warn("gRPC Rerank 调用失败，尝试远程 HTTP 或本地 fallback: {}", e.getMessage());
            }
        }

        if (!remoteEnabled) {
            log.info("远程重排序已关闭，使用本地语义重排序");
            return localReranker.rerank(query, candidates, topK);
        }

        try {
            return callDashScopeRerank(query, candidates, topK);
        } catch (Exception e) {
            log.warn("DashScope Rerank 调用失败，降级到本地语义重排序: {}", e.getMessage());
            return localReranker.rerank(query, candidates, topK);
        }
    }

    /**
     * 调用 gRPC Python 子服务进行重排序
     */
    private List<RetrievedChunk> callGrpcRerank(String query, List<RetrievedChunk> candidates, int topK) {
        List<String> documents = candidates.stream()
                .map(RetrievedChunk::getContent)
                .toList();

        List<Float> scores = aiServiceGrpcClient.rerank(query, documents, "cross-encoder");
        if (scores == null || scores.size() != candidates.size()) {
            throw new IllegalStateException("gRPC Rerank 返回分数数量不匹配");
        }

        List<RetrievedChunk> reranked = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            RetrievedChunk chunk = candidates.get(i);
            chunk.setRerankScore(scores.get(i));
            reranked.add(chunk);
        }
        reranked.sort((a, b) -> Float.compare(b.getRerankScore(), a.getRerankScore()));

        List<RetrievedChunk> topResults = reranked.subList(0, Math.min(topK, reranked.size()));
        log.info("gRPC Rerank 完成: {} 候选 → top-{}", candidates.size(), topResults.size());
        return topResults;
    }

    /**
     * 调用阿里云 DashScope gte-rerank 接口
     * 文档: https://help.aliyun.com/document_detail/2712193.html
     */
    private List<RetrievedChunk> callDashScopeRerank(String query, List<RetrievedChunk> candidates, int topK) {
        List<String> documents = candidates.stream()
                .map(RetrievedChunk::getContent)
                .toList();

        // 构造请求体
        JSONObject input = new JSONObject();
        input.put("query", query);
        input.put("documents", documents);

        JSONObject parameters = new JSONObject();
        parameters.put("top_n", Math.min(topK, candidates.size()));
        parameters.put("return_documents", false);

        JSONObject requestBody = new JSONObject();
        requestBody.put("model", rerankModel);
        requestBody.put("input", input);
        requestBody.put("parameters", parameters);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        HttpEntity<String> entity = new HttpEntity<>(requestBody.toJSONString(), headers);

        ResponseEntity<String> response = restTemplate.postForEntity(rerankApiUrl, entity, String.class);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("DashScope Rerank 返回错误: " + response.getStatusCode());
        }

        // 解析响应: output.results[].{index, relevance_score}
        JSONObject result = JSON.parseObject(response.getBody());
        JSONArray results = result.getJSONObject("output").getJSONArray("results");

        List<RetrievedChunk> reranked = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            JSONObject item = results.getJSONObject(i);
            int originalIndex = item.getIntValue("index");
            float score = item.getFloatValue("relevance_score");

            RetrievedChunk chunk = candidates.get(originalIndex);
            chunk.setRerankScore(score);
            reranked.add(chunk);
        }

        log.info("DashScope Rerank 完成: {} 候选 → top-{}", candidates.size(), reranked.size());
        return reranked;
    }

    private List<RetrievedChunk> setDefaultScores(List<RetrievedChunk> chunks) {
        for (RetrievedChunk chunk : chunks) {
            if (chunk.getRerankScore() == 0f) chunk.setRerankScore(chunk.getScore());
        }
        return chunks;
    }
}

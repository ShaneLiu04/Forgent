package com.simon.agentcraft.service.rag;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class LocalRerankerTest {

    private EmbeddingModel embeddingModel;
    private LocalReranker localReranker;

    private static float[] vector(int dim, double... values) {
        float[] v = new float[dim];
        for (int i = 0; i < values.length && i < dim; i++) {
            v[i] = (float) values[i];
        }
        return v;
    }

    @BeforeEach
    void setUp() {
        embeddingModel = Mockito.mock(EmbeddingModel.class);
        // 查询向量固定为 [1,0,0...]
        when(embeddingModel.embed("query")).thenReturn(vector(4, 1, 0, 0, 0));
        // 候选 1 与查询完全相同
        when(embeddingModel.embed("alpha query exact")).thenReturn(vector(4, 1, 0, 0, 0));
        // 候选 2 正交
        when(embeddingModel.embed("beta unrelated content")).thenReturn(vector(4, 0, 1, 0, 0));
        // 候选 3 部分相关
        when(embeddingModel.embed("gamma query partial overlap")).thenReturn(vector(4, 0.6, 0.8, 0, 0));

        localReranker = new LocalReranker(embeddingModel);
        ReflectionTestUtils.setField(localReranker, "enabled", true);
        ReflectionTestUtils.setField(localReranker, "keywordWeight", 0.0);
    }

    private static RetrievedChunk chunk(String id, String content, float score) {
        RetrievedChunk c = new RetrievedChunk();
        c.setId(id);
        c.setContent(content);
        c.setScore(score);
        return c;
    }

    @Test
    void emptyCandidatesReturnEmpty() {
        assertTrue(localReranker.rerank("query", List.of(), 5).isEmpty());
        assertTrue(localReranker.rerank("query", null, 5).isEmpty());
    }

    @Test
    void reranksByCosineSimilarity() {
        List<RetrievedChunk> candidates = List.of(
                chunk("c2", "beta unrelated content", 0.9f),
                chunk("c3", "gamma query partial overlap", 0.5f),
                chunk("c1", "alpha query exact", 0.3f)
        );

        List<RetrievedChunk> result = localRankerRank(candidates, 3);
        assertEquals(3, result.size());
        assertEquals("c1", result.get(0).getId());
        assertEquals("c3", result.get(1).getId());
        assertEquals("c2", result.get(2).getId());
        assertTrue(result.get(0).getRerankScore() > result.get(1).getRerankScore());
    }

    @Test
    void returnsTopK() {
        List<RetrievedChunk> candidates = List.of(
                chunk("c2", "beta unrelated content", 0.9f),
                chunk("c1", "alpha query exact", 0.3f)
        );
        List<RetrievedChunk> result = localRankerRank(candidates, 1);
        assertEquals(1, result.size());
        assertEquals("c1", result.get(0).getId());
    }

    @Test
    void disabledReturnsOriginalOrder() {
        ReflectionTestUtils.setField(localReranker, "enabled", false);
        List<RetrievedChunk> candidates = List.of(
                chunk("c2", "beta unrelated content", 0.9f),
                chunk("c1", "alpha query exact", 0.3f)
        );
        List<RetrievedChunk> result = localReranker.rerank("query", candidates, 2);
        assertEquals("c2", result.get(0).getId());
        assertEquals("c1", result.get(1).getId());
    }

    private List<RetrievedChunk> localRankerRank(List<RetrievedChunk> candidates, int topK) {
        return localReranker.rerank("query", candidates, topK);
    }
}

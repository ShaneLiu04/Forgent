package com.simon.agentcraft.service.rag;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class CrossEncoderRerankerTest {

    private static RetrievedChunk chunk(String id, String content, float score) {
        RetrievedChunk c = new RetrievedChunk();
        c.setId(id);
        c.setContent(content);
        c.setScore(score);
        return c;
    }

    @Test
    void remoteDisabledUsesLocalReranker() {
        LocalReranker localReranker = Mockito.mock(LocalReranker.class);
        CrossEncoderReranker reranker = new CrossEncoderReranker(localReranker, null);
        ReflectionTestUtils.setField(reranker, "remoteEnabled", false);

        List<RetrievedChunk> candidates = List.of(
                chunk("c1", "content one", 0.5f),
                chunk("c2", "content two", 0.6f),
                chunk("c3", "content three", 0.7f)
        );
        List<RetrievedChunk> expected = List.of(chunk("c3", "content three", 0.7f));
        when(localReranker.rerank(anyString(), anyList(), anyInt())).thenReturn(expected);

        List<RetrievedChunk> result = reranker.rerank("query", candidates, 2);
        assertEquals(expected, result);
        verify(localReranker, times(1)).rerank("query", candidates, 2);
    }

    @Test
    void fallbackToLocalWhenRemoteFails() {
        LocalReranker localReranker = Mockito.mock(LocalReranker.class);
        CrossEncoderReranker reranker = new CrossEncoderReranker(localReranker, null);
        ReflectionTestUtils.setField(reranker, "remoteEnabled", true);
        ReflectionTestUtils.setField(reranker, "apiKey", "invalid-key");
        ReflectionTestUtils.setField(reranker, "rerankApiUrl", "http://127.0.0.1:1/rerank");

        List<RetrievedChunk> candidates = List.of(
                chunk("c1", "content one", 0.5f),
                chunk("c2", "content two", 0.6f),
                chunk("c3", "content three", 0.7f)
        );
        List<RetrievedChunk> expected = List.of(chunk("c3", "content three", 0.7f));
        when(localReranker.rerank(anyString(), anyList(), anyInt())).thenReturn(expected);

        List<RetrievedChunk> result = reranker.rerank("query", candidates, 2);
        assertEquals(expected, result);
        verify(localReranker, times(1)).rerank("query", candidates, 2);
    }

    @Test
    void returnsEarlyWhenCandidatesNotExceedTopK() {
        LocalReranker localReranker = Mockito.mock(LocalReranker.class);
        CrossEncoderReranker reranker = new CrossEncoderReranker(localReranker, null);

        List<RetrievedChunk> candidates = List.of(chunk("c1", "content", 0.5f));
        List<RetrievedChunk> result = reranker.rerank("query", candidates, 5);
        assertEquals(1, result.size());
        assertEquals(0.5f, result.get(0).getRerankScore());
        verifyNoInteractions(localReranker);
    }
}

package com.simon.agentcraft.service.rag;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProvenanceServiceTest {

    private final ProvenanceService service = new ProvenanceService();

    private static RetrievedChunk chunk(String id, String content, String sourceName, float score, RetrievedChunk.Source source) {
        RetrievedChunk c = new RetrievedChunk();
        c.setId(id);
        c.setContent(content);
        c.setSourceName(sourceName);
        c.setScore(score);
        c.setSource(source);
        return c;
    }

    @Test
    void emptyInputsReturnEmptyList() {
        assertTrue(service.extractProvenance(null, List.of()).isEmpty());
        assertTrue(service.extractProvenance("answer", null).isEmpty());
        assertTrue(service.extractProvenance("", List.of(chunk("1", "text", "doc", 0.9f, RetrievedChunk.Source.VECTOR))).isEmpty());
    }

    @Test
    void mapsSentenceToRelevantChunk() {
        List<RetrievedChunk> chunks = List.of(
                chunk("c1", "AgentCraft 使用 Spring Boot 3.4 构建后端服务", "architecture_doc", 0.95f, RetrievedChunk.Source.VECTOR),
                chunk("c2", "Vue 3.5 用于前端界面渲染", "前端文档", 0.85f, RetrievedChunk.Source.BM25)
        );

        List<Map<String, Object>> provenance = service.extractProvenance(
                "系统后端基于 Spring Boot 3.4 构建。前端采用 Vue 3.5 进行渲染。", chunks);

        assertTrue(provenance.size() >= 1);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> refs0 = (List<Map<String, Object>>) provenance.get(0).get("references");
        assertFalse(refs0.isEmpty());
        assertEquals("c1", refs0.get(0).get("chunkId"));
        assertEquals("architecture_doc", refs0.get(0).get("documentName"));
    }

    @Test
    void fallbackNoticeDoesNotGenerateReferences() {
        List<RetrievedChunk> chunks = List.of(
                chunk("c1", "Spring Boot 是 Java 框架", "doc", 0.9f, RetrievedChunk.Source.VECTOR)
        );
        List<Map<String, Object>> provenance = service.extractProvenance(
                "我不知道答案。\n（当前为兜底回复，未命中知识库）", chunks);
        assertTrue(provenance.isEmpty());
    }
}

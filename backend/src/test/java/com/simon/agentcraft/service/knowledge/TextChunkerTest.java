package com.simon.agentcraft.service.knowledge;

import com.simon.agentcraft.config.AiConfigHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * 文本切分器单元测试
 */
class TextChunkerTest {

    private AiConfigHolder aiConfigHolder;
    private TextChunker chunker;

    @BeforeEach
    void setUp() {
        aiConfigHolder = Mockito.mock(AiConfigHolder.class);
        when(aiConfigHolder.getInt(eq("rag.chunk_size"), anyInt())).thenReturn(400);
        when(aiConfigHolder.getInt(eq("rag.chunk_overlap"), anyInt())).thenReturn(50);
        chunker = new TextChunker(new StructuredDocumentParser(), aiConfigHolder);
    }

    @Test
    void shouldChunkPlainText() {
        String text = "第一段内容。第二段内容。".repeat(50);
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");

        assertFalse(chunks.isEmpty());
        assertTrue(chunks.get(0).getContent().length() > 10);
        assertEquals(1L, chunks.get(0).getKnowledgeBaseId());
        assertEquals("tech", chunks.get(0).getCategory());
    }

    @Test
    void shouldPreserveTableAsSingleChunk() {
        String text = "| A | B |\n| - | - |\n| 1 | 2 |\n\n普通段落。";
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");

        long tableCount = chunks.stream()
                .filter(c -> "table".equals(c.getContentType()))
                .count();
        assertTrue(tableCount >= 1);
        TextChunker.TextChunk tableChunk = chunks.stream()
                .filter(c -> "table".equals(c.getContentType()))
                .findFirst()
                .orElseThrow();
        assertTrue(tableChunk.getContent().contains("| A | B |"));
    }

    @Test
    void shouldPreserveCodeAsSingleChunk() {
        String text = "```java\npublic class A {\n  public static void main(String[] args) {}\n}\n```\n\n说明段落。";
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");

        TextChunker.TextChunk codeChunk = chunks.stream()
                .filter(c -> "code".equals(c.getContentType()))
                .findFirst()
                .orElseThrow();
        assertTrue(codeChunk.getContent().contains("public class A"));
    }

    @Test
    void shouldSetChapterFromHeading() {
        String text = "# 第一章\n\n本章介绍一些基础概念，帮助读者快速入门。\n\n## 1.1 小节\n\n小节内容详细说明相关技术细节。";
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");

        TextChunker.TextChunk bodyChunk = chunks.stream()
                .filter(c -> "general".equals(c.getContentType()))
                .findFirst()
                .orElseThrow();
        assertEquals("第一章", bodyChunk.getChapter());
    }

    @Test
    void shouldSetFaqQuestionAsChapter() {
        String text = "Q: 什么是 RAG？\nRAG 是检索增强生成技术。";
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");

        TextChunker.TextChunk faqChunk = chunks.stream()
                .filter(c -> "faq".equals(c.getContentType()))
                .findFirst()
                .orElseThrow();
        assertEquals("什么是 RAG？", faqChunk.getChapter());
    }

    @Test
    void shouldSkipTooShortChunks() {
        String text = "a";
        List<TextChunker.TextChunk> chunks = chunker.chunk(text, 1L, "tech");
        assertTrue(chunks.isEmpty());
    }
}

package com.simon.agentcraft.service.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 结构化文档解析器单元测试
 */
class StructuredDocumentParserTest {

    private final StructuredDocumentParser parser = new StructuredDocumentParser();

    @Test
    void shouldParseHeadings() {
        String text = "# 标题一\n\n正文第一段。\n\n## 标题二\n\n正文第二段。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(4, blocks.size());
        assertEquals(StructuredDocumentParser.BlockType.HEADING, blocks.get(0).type());
        assertEquals("标题一", blocks.get(0).title());
        assertEquals(1, blocks.get(0).level());

        assertEquals(StructuredDocumentParser.BlockType.HEADING, blocks.get(2).type());
        assertEquals("标题二", blocks.get(2).title());
        assertEquals(2, blocks.get(2).level());
    }

    @Test
    void shouldParseTable() {
        String text = "| 列A | 列B |\n| --- | --- |\n| 1 | 2 |\n| 3 | 4 |\n\n后续段落。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(2, blocks.size());
        assertEquals(StructuredDocumentParser.BlockType.TABLE, blocks.get(0).type());
        assertTrue(blocks.get(0).content().contains("列A"));
        assertEquals(StructuredDocumentParser.BlockType.PARAGRAPH, blocks.get(1).type());
    }

    @Test
    void shouldParseFencedCode() {
        String text = "```java\npublic class A {}\n```\n\n普通段落。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(2, blocks.size());
        assertEquals(StructuredDocumentParser.BlockType.CODE, blocks.get(0).type());
        assertTrue(blocks.get(0).content().contains("public class A"));
    }

    @Test
    void shouldParseFaq() {
        String text = "Q: 什么是 RAG？\nRAG 是检索增强生成。\n\nQ: 有什么用？\n用于知识问答。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(2, blocks.size());
        assertEquals(StructuredDocumentParser.BlockType.FAQ, blocks.get(0).type());
        assertEquals("什么是 RAG？", blocks.get(0).title());
        assertTrue(blocks.get(0).content().contains("RAG 是检索增强生成"));
    }

    @Test
    void shouldParseList() {
        String text = "- 第一项\n- 第二项\n\n普通段落。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(2, blocks.size());
        assertEquals(StructuredDocumentParser.BlockType.LIST, blocks.get(0).type());
        assertTrue(blocks.get(0).content().contains("第一项"));
    }

    @Test
    void shouldCarryChapterContext() {
        String text = "# 第一章\n\n本章介绍基础概念。\n\n## 1.1 小节\n\n小节内容。";
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        assertEquals(4, blocks.size());
        assertEquals("第一章", blocks.get(1).title());
        assertEquals("1.1 小节", blocks.get(3).title());
    }

    @Test
    void shouldHandleEmptyInput() {
        assertTrue(parser.parse("").isEmpty());
        assertTrue(parser.parse("   ").isEmpty());
        assertTrue(parser.parse(null).isEmpty());
    }
}

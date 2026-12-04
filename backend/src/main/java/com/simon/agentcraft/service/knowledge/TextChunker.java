package com.simon.agentcraft.service.knowledge;

import com.simon.agentcraft.config.AiConfigHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 文本智能切分器（结构感知版）
 * <p>
 * 基于 {@link StructuredDocumentParser} 输出的语义块，对不同结构采用差异化切片策略：
 * <ul>
 *   <li>标题：单独成块，保留层级信息</li>
 *   <li>表格：整表作为一个切片，避免按字数破坏行关系</li>
 *   <li>代码块：整段作为一个切片，保留缩进与语法</li>
 *   <li>FAQ：每个问答对作为一个切片，问题作为章节标题</li>
 *   <li>列表：相邻列表项适度合并</li>
 *   <li>普通段落：按目标大小合并，超长按句子切分</li>
 * </ul>
 * 切片大小与重叠长度从 {@link AiConfigHolder} 动态读取，支持 AI 配置中心热更新。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TextChunker {

    private static final int DEFAULT_TARGET_CHUNK_SIZE = 400;
    private static final int DEFAULT_MAX_CHUNK_SIZE = 600;
    private static final int DEFAULT_OVERLAP_SIZE = 50;

    private final StructuredDocumentParser parser;
    private final AiConfigHolder aiConfigHolder;

    /**
     * 切分文本为 Chunk 列表
     *
     * @param text            原始文本
     * @param knowledgeBaseId 所属知识库 ID
     * @param category        分类
     * @return Chunk 列表
     */
    public List<TextChunk> chunk(String text, Long knowledgeBaseId, String category) {
        int targetSize = getTargetSize();
        int maxSize = getMaxSize();
        int overlap = getOverlapSize();

        List<TextChunk> chunks = new ArrayList<>();
        List<StructuredDocumentParser.DocumentBlock> blocks = parser.parse(text);

        String currentChapter = "";
        int chunkIndex = 0;

        for (StructuredDocumentParser.DocumentBlock block : blocks) {
            if (block.type() == StructuredDocumentParser.BlockType.HEADING) {
                currentChapter = block.title();
                // 标题本身也作为一个小切片，便于通过章节标题召回
                TextChunk chunk = buildChunk(block.content(), chunkIndex++, knowledgeBaseId, category,
                        currentChapter, 0, "heading");
                if (chunk != null) {
                    chunks.add(chunk);
                }
                continue;
            }

            List<String> pieces = splitBlock(block, targetSize, maxSize, overlap);
            for (String piece : pieces) {
                String chapter = resolveChapter(block, currentChapter);
                String contentType = mapBlockType(block.type());
                TextChunk chunk = buildChunk(piece, chunkIndex++, knowledgeBaseId, category,
                        chapter, 0, contentType);
                if (chunk != null) {
                    chunks.add(chunk);
                }
            }

            // 更新当前章节上下文（标题块已处理，这里用 FAQ/Definition 的问题或术语）
            if (block.type() == StructuredDocumentParser.BlockType.FAQ
                    || block.type() == StructuredDocumentParser.BlockType.DEFINITION) {
                if (!block.title().isEmpty()) {
                    currentChapter = block.title();
                }
            }
        }

        log.info("[TextChunker] 文本切分完成: 语义块={}，有效切片={}，目标大小={}，重叠={}",
                blocks.size(), chunks.size(), targetSize, overlap);
        return chunks;
    }

    /**
     * 按块类型拆分内容
     */
    private List<String> splitBlock(StructuredDocumentParser.DocumentBlock block,
                                    int targetSize, int maxSize, int overlap) {
        return switch (block.type()) {
            case TABLE, CODE -> keepIntact(block.content(), maxSize);
            case FAQ -> keepIntact(block.content(), maxSize);
            case LIST -> splitList(block.content(), targetSize, maxSize, overlap);
            case DEFINITION -> splitBySentence(block.content(), targetSize, maxSize, overlap);
            case PARAGRAPH -> splitBySentence(block.content(), targetSize, maxSize, overlap);
            default -> splitBySentence(block.content(), targetSize, maxSize, overlap);
        };
    }

    /**
     * 表格/代码/FAQ 尽量保持完整；若超长则按句子/行切分
     */
    private List<String> keepIntact(String content, int maxSize) {
        List<String> result = new ArrayList<>();
        if (content.length() <= maxSize) {
            result.add(content);
            return result;
        }
        // 超长代码/表格按行切分，每块不超过 maxSize
        String[] lines = content.split("\\n");
        StringBuilder buffer = new StringBuilder();
        for (String line : lines) {
            if (buffer.length() + line.length() + 1 > maxSize && !buffer.isEmpty()) {
                result.add(buffer.toString().trim());
                buffer.setLength(0);
            }
            if (!buffer.isEmpty()) buffer.append("\n");
            buffer.append(line);
        }
        if (!buffer.isEmpty()) {
            result.add(buffer.toString().trim());
        }
        return result;
    }

    /**
     * 列表块：按目标大小合并相邻列表项
     */
    private List<String> splitList(String content, int targetSize, int maxSize, int overlap) {
        String[] items = content.split("\\n");
        List<String> result = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        for (String item : items) {
            String trimmed = item.trim();
            if (trimmed.isEmpty()) continue;

            if (buffer.length() + trimmed.length() + 1 > targetSize && !buffer.isEmpty()) {
                result.add(buffer.toString().trim());
                buffer.setLength(0);
            }
            if (!buffer.isEmpty()) buffer.append("\n");
            buffer.append(trimmed);
        }
        if (!buffer.isEmpty()) {
            result.add(buffer.toString().trim());
        }
        return result;
    }

    /**
     * 按句子切分超长段落，保留重叠窗口
     */
    private List<String> splitBySentence(String content, int targetSize, int maxSize, int overlap) {
        List<String> result = new ArrayList<>();
        String[] sentences = content.split("(?<=[。！？；\\.!?;\\n])");
        StringBuilder buffer = new StringBuilder();

        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) continue;

            if (buffer.length() + trimmed.length() > targetSize && !buffer.isEmpty()) {
                result.add(buffer.toString().trim());
                // 保留重叠
                String overlapText = buffer.length() > overlap
                        ? buffer.substring(buffer.length() - overlap)
                        : buffer.toString();
                buffer = new StringBuilder(overlapText);
            }
            buffer.append(trimmed);
        }

        if (!buffer.isEmpty()) {
            String last = buffer.toString().trim();
            if (last.length() > maxSize) {
                // 极端情况下仍超过 maxSize，按字符硬截断
                for (int i = 0; i < last.length(); i += maxSize) {
                    result.add(last.substring(i, Math.min(i + maxSize, last.length())));
                }
            } else {
                result.add(last);
            }
        }
        return result;
    }

    private String resolveChapter(StructuredDocumentParser.DocumentBlock block, String currentChapter) {
        if (block.title() != null && !block.title().isEmpty()) {
            return block.title();
        }
        return currentChapter;
    }

    private String mapBlockType(StructuredDocumentParser.BlockType type) {
        return switch (type) {
            case HEADING -> "heading";
            case TABLE -> "table";
            case CODE -> "code";
            case FAQ -> "faq";
            case LIST -> "list";
            case DEFINITION -> "definition";
            default -> "general";
        };
    }

    private TextChunk buildChunk(String content, int chunkIndex, Long knowledgeBaseId,
                                 String category, String chapter, int pageNumber, String contentType) {
        if (content == null || content.trim().length() < 10) {
            return null;
        }
        TextChunk chunk = new TextChunk();
        chunk.setContent(content.trim());
        chunk.setChunkIndex(chunkIndex);
        chunk.setKnowledgeBaseId(knowledgeBaseId);
        chunk.setCategory(category);
        chunk.setChapter(chapter);
        chunk.setPageNumber(pageNumber);
        chunk.setContentType(contentType);
        return chunk;
    }

    private int getTargetSize() {
        int size = aiConfigHolder.getInt("rag.chunk_size", DEFAULT_TARGET_CHUNK_SIZE);
        return Math.max(128, Math.min(size, 2048));
    }

    private int getMaxSize() {
        int size = aiConfigHolder.getInt("rag.chunk_size", DEFAULT_TARGET_CHUNK_SIZE);
        // maxSize 默认比 targetSize 大 20%，但不超过 2048
        return Math.max(size, Math.min((int) (size * 1.2), 2048));
    }

    private int getOverlapSize() {
        int overlap = aiConfigHolder.getInt("rag.chunk_overlap", DEFAULT_OVERLAP_SIZE);
        return Math.max(0, Math.min(overlap, 512));
    }

    /**
     * 文本切片数据结构
     */
    public static class TextChunk {
        private Long id;
        private String content;
        private int chunkIndex;
        private Long knowledgeBaseId;
        private String category;
        private String contentType;
        private int pageNumber;
        private String chapter;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public int getChunkIndex() {
            return chunkIndex;
        }

        public void setChunkIndex(int chunkIndex) {
            this.chunkIndex = chunkIndex;
        }

        public Long getKnowledgeBaseId() {
            return knowledgeBaseId;
        }

        public void setKnowledgeBaseId(Long knowledgeBaseId) {
            this.knowledgeBaseId = knowledgeBaseId;
        }

        public String getCategory() {
            return category;
        }

        public void setCategory(String category) {
            this.category = category;
        }

        public String getContentType() {
            return contentType;
        }

        public void setContentType(String contentType) {
            this.contentType = contentType;
        }

        public int getPageNumber() {
            return pageNumber;
        }

        public void setPageNumber(int pageNumber) {
            this.pageNumber = pageNumber;
        }

        public String getChapter() {
            return chapter;
        }

        public void setChapter(String chapter) {
            this.chapter = chapter;
        }
    }
}

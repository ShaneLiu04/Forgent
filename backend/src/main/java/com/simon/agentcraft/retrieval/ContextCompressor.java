package com.simon.agentcraft.retrieval;

import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 上下文压缩器
 * 去除冗余切片，将超长内容截断，保留与 query 最相关的核心信息
 *
 * 压缩策略：
 *   1. 去重：内容前 50 个字符相同的切片视为重复，保留 rerankScore 更高的那条
 *   2. 截断：单条切片内容超过 maxTokens/chunk 时截断
 *   3. 总量控制：保留结果集总字符数不超过 maxTokens * 4（粗估 1 token ≈ 4 字符）
 */
@Slf4j
@Component
public class ContextCompressor {

    /** 每条切片默认最大字符数 */
    private static final int DEFAULT_CHUNK_MAX_CHARS = 800;

    /**
     * 压缩切片列表
     *
     * @param chunks    原始切片（已按 rerankScore 降序）
     * @param query     用户问题（保留用于后续扩展关键词高亮等逻辑）
     * @param maxTokens 目标 Token 上限（估算：1 token ≈ 2 中文字符）
     * @return 压缩去重后的切片列表
     */
    public List<RetrievedChunk> compress(List<RetrievedChunk> chunks,
                                          String query,
                                          int maxTokens) {
        if (chunks == null || chunks.isEmpty()) {
            return new ArrayList<>();
        }

        int maxTotalChars = maxTokens * 2; // 粗估

        // ---- Step 1: 去重（内容前50字相同视为重复）----
        List<RetrievedChunk> deduplicated = deduplicate(chunks);

        // ---- Step 2: 截断单条超长切片 ----
        List<RetrievedChunk> truncated = truncateChunks(deduplicated, DEFAULT_CHUNK_MAX_CHARS);

        // ---- Step 3: 按总字符数控制 ----
        List<RetrievedChunk> result = limitByTotalChars(truncated, maxTotalChars);

        log.info("[ContextCompressor] 原始={}条 → 去重={}条 → 截断后={}条 → 最终={}条",
                chunks.size(), deduplicated.size(), truncated.size(), result.size());

        return result;
    }

    // ==================== 私有方法 ====================

    private List<RetrievedChunk> deduplicate(List<RetrievedChunk> chunks) {
        List<RetrievedChunk> result = new ArrayList<>();
        Set<String> seenPrefixes = new LinkedHashSet<>();

        for (RetrievedChunk chunk : chunks) {
            String content = chunk.getContent();
            if (content == null || content.isBlank()) continue;

            String prefix = content.substring(0, Math.min(50, content.length())).trim();
            if (!seenPrefixes.contains(prefix)) {
                seenPrefixes.add(prefix);
                result.add(chunk);
            } else {
                log.debug("[ContextCompressor] 去重切片: prefix='{}'", prefix);
            }
        }
        return result;
    }

    private List<RetrievedChunk> truncateChunks(List<RetrievedChunk> chunks, int maxCharsPerChunk) {
        List<RetrievedChunk> result = new ArrayList<>();
        for (RetrievedChunk chunk : chunks) {
            String content = chunk.getContent();
            if (content != null && content.length() > maxCharsPerChunk) {
                // 创建新对象，避免修改原始数据
                RetrievedChunk truncated = new RetrievedChunk();
                truncated.setId(chunk.getId());
                truncated.setContent(content.substring(0, maxCharsPerChunk) + "…");
                truncated.setScore(chunk.getScore());
                truncated.setCategory(chunk.getCategory());
                truncated.setContentType(chunk.getContentType());
                truncated.setChapter(chunk.getChapter());
                truncated.setPageNumber(chunk.getPageNumber());
                truncated.setKnowledgeBaseId(chunk.getKnowledgeBaseId());
                truncated.setSourceName(chunk.getSourceName());
                truncated.setSourceRef(chunk.getSourceRef());
                truncated.setSource(chunk.getSource());
                truncated.setRrfRank(chunk.getRrfRank());
                truncated.setRerankScore(chunk.getRerankScore());
                result.add(truncated);
            } else {
                result.add(chunk);
            }
        }
        return result;
    }

    private List<RetrievedChunk> limitByTotalChars(List<RetrievedChunk> chunks, int maxTotalChars) {
        List<RetrievedChunk> result = new ArrayList<>();
        int totalChars = 0;
        for (RetrievedChunk chunk : chunks) {
            int len = chunk.getContent() != null ? chunk.getContent().length() : 0;
            if (totalChars + len > maxTotalChars) {
                break;
            }
            result.add(chunk);
            totalChars += len;
        }
        return result;
    }
}

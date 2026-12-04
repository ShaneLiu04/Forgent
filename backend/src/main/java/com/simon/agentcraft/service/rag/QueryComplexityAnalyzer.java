package com.simon.agentcraft.service.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 查询复杂度分析器
 *
 * <p>用于 RAG 链路剪枝：判断查询是否需要完整的多步处理流程，
 * 从而跳过不必要的步骤（如 Query 改写、联网搜索、BM25 检索、上下文压缩）。
 *
 * @author AgentCraft-Claw
 */
@Slf4j
@Component
public class QueryComplexityAnalyzer {

    /**
     * 判断是否为简单查询
     *
     * <p>规则：
     * <ul>
     *   <li>查询长度 <= 5 个字符</li>
     *   <li>或按空白分隔后的单词数 <= 3 个</li>
     * </ul>
     *
     * <p>简单查询通常不需要 Query Rewriter 进行语义扩展，
     * 直接使用原始查询即可进入检索阶段。
     *
     * @param query 用户原始查询
     * @return true 表示简单查询，可跳过 Query Rewriter
     */
    public boolean isSimpleQuery(String query) {
        if (query == null || query.isBlank()) {
            log.debug("[查询复杂度] 查询为空，判定为简单查询");
            return true;
        }
        String trimmed = query.trim();
        if (trimmed.length() <= 5) {
            log.debug("[查询复杂度] 查询长度 <= 5，判定为简单查询: '{}'", query);
            return true;
        }
        String[] words = trimmed.split("\\s+");
        if (words.length <= 3) {
            log.debug("[查询复杂度] 查询单词数 <= 3，判定为简单查询: '{}', words={}", query, words.length);
            return true;
        }
        log.debug("[查询复杂度] 查询为复杂查询: '{}', length={}, words={}", query, trimmed.length(), words.length);
        return false;
    }

    /**
     * 判断是否仅需知识库检索（无需联网搜索）
     *
     * <p>规则：知识库 ID 列表非空且未启用联网搜索。
     * 当用户明确指定了知识库范围，且系统未开启联网搜索时，
     * 可以跳过联网搜索步骤，仅执行本地知识库检索。
     *
     * @param kbIds            知识库 ID 列表
     * @param webSearchEnabled 是否启用联网搜索
     * @return true 表示仅需知识库检索，可跳过联网搜索
     */
    public boolean isKnowledgeBaseOnly(List<Long> kbIds, boolean webSearchEnabled) {
        boolean result = kbIds != null && !kbIds.isEmpty() && !webSearchEnabled;
        if (result) {
            log.debug("[查询复杂度] 知识库查询明确，跳过联网搜索: kbIds={}, webSearchEnabled={}", kbIds, webSearchEnabled);
        }
        return result;
    }
}

package com.simon.agentcraft.service.rag;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Query Intent 缓存结果对象
 *
 * <p>存储基于 Embedding 相似度匹配的查询意图缓存结果，
 * 包含完整的检索结果、回答、来源和溯源信息。
 *
 * @author AgentCraft-Claw
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class QueryIntentResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 原始 chunk ID 列表 */
    private List<String> chunkIds;

    /** 重排序后的 chunk ID 列表 */
    private List<String> rerankedIds;

    /** 完整回答文本 */
    private String answer;

    /** 来源引用列表 */
    private List<Map<String, Object>> sources;

    /** 答案句子级溯源 */
    private List<Map<String, Object>> provenance;

    /** 改写后的查询 */
    private String rewrittenQuery;

    /** 检索日志 */
    private Map<String, Object> retrievalLog;
}

package com.simon.agentcraft.claw;

import com.simon.agentcraft.mcp.WebSearchTool;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * ResearchClaw：研究工具爪，整合多源信息收集能力
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ResearchClaw implements Claw<ResearchClaw.ResearchInput, ResearchClaw.ResearchResult> {

    private final KnowledgeClaw knowledgeClaw;
    private final WebSearchTool webSearchTool;

    @Override public String getClawId() { return "research"; }
    @Override public String getClawName() { return "研究工具"; }
    @Override public String getClawDescription() { return "整合多源信息收集能力，包括知识库检索、网页搜索、数据查询、学术搜索、金融数据、法律数据和企业数据。支持多源交叉验证。"; }
    @Override public ClawType getClawType() { return ClawType.BUILT_IN; }
    @Override public String getCapability() { return "research_multi_source"; }

    @Override
    public ResearchResult execute(ResearchInput input) {
        log.info("[ResearchClaw] 执行研究: query='{}' sources={}", input.getQuery(), input.getSources());
        String query = input.getQuery();
        List<SourceResult> results = new ArrayList<>();

        if (input.getSources().contains(SourceType.KNOWLEDGE_BASE)) {
            try {
                KnowledgeClaw.KnowledgeInput kbInput = new KnowledgeClaw.KnowledgeInput();
                kbInput.setQuery(query); kbInput.setKbIds(input.getKbIds());
                kbInput.setStrategy(KnowledgeClaw.RetrievalStrategy.HYBRID);
                kbInput.setVectorTopK(10); kbInput.setBm25TopK(10); kbInput.setRerankTopK(5);
                KnowledgeClaw.KnowledgeResult kbResult = knowledgeClaw.execute(kbInput);
                results.add(new SourceResult(SourceType.KNOWLEDGE_BASE, kbResult.getChunks(), kbResult.getReturned()));
            } catch (Exception e) { log.warn("[ResearchClaw] 知识库检索失败: {}", e.getMessage()); }
        }

        if (input.getSources().contains(SourceType.WEB)) {
            try {
                List<RetrievedChunk> webChunks = webSearchTool.webSearch(query, input.getWebMaxResults() != null ? input.getWebMaxResults() : 5);
                results.add(new SourceResult(SourceType.WEB, webChunks, webChunks.size()));
            } catch (Exception e) { log.warn("[ResearchClaw] 网页搜索失败: {}", e.getMessage()); }
        }

        List<RetrievedChunk> merged = mergeAndDeduplicate(results);
        ResearchResult result = new ResearchResult();
        result.setQuery(query); result.setSourceResults(results); result.setMergedChunks(merged);
        result.setTotalSources(results.size()); result.setTotalResults(merged.size());
        log.info("[ResearchClaw] 研究完成: sources={} totalResults={}", results.size(), merged.size());
        return result;
    }

    private List<RetrievedChunk> mergeAndDeduplicate(List<SourceResult> results) {
        Map<String, RetrievedChunk> merged = new LinkedHashMap<>();
        for (SourceResult sr : results) {
            for (RetrievedChunk chunk : sr.getChunks()) {
                String key = chunk.getContent() != null ? chunk.getContent().substring(0, Math.min(50, chunk.getContent().length())) : "";
                merged.putIfAbsent(key, chunk);
            }
        }
        return new ArrayList<>(merged.values());
    }

    @Override public Map<String, Object> getParameterSchema() { return Map.of("query", Map.of("type", "string", "description", "研究查询词"), "sources", Map.of("type", "array", "description", "数据源列表"), "kbIds", Map.of("type", "array", "description", "知识库ID列表")); }

    @Data public static class ResearchInput { private String query; private List<Long> kbIds; private Set<SourceType> sources = EnumSet.of(SourceType.KNOWLEDGE_BASE, SourceType.WEB); private Integer webMaxResults = 5; }
    @Data public static class ResearchResult { private String query; private List<SourceResult> sourceResults; private List<RetrievedChunk> mergedChunks; private int totalSources; private int totalResults; }
    @Data public static class SourceResult { private final SourceType sourceType; private final List<RetrievedChunk> chunks; private final int count; }
    public enum SourceType { KNOWLEDGE_BASE, WEB, DATA_QUERY, SCHOLAR, FINANCE, LEGAL, ENTERPRISE }
}

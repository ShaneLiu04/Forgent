package com.simon.agentcraft.graphrag;

import com.simon.agentcraft.graphrag.entity.GraphEntity;
import com.simon.agentcraft.graphrag.entity.GraphRelation;
import com.simon.agentcraft.graphrag.repository.GraphEntityRepository;
import com.simon.agentcraft.graphrag.repository.GraphRelationRepository;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import com.simon.agentcraft.service.rag.VectorRetriever;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Record;
import org.neo4j.driver.Session;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Graph RAG 检索服务
 * 基于知识图谱的语义检索，与向量检索融合（RRF）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GraphRagService {

    private final GraphEntityRepository graphEntityRepository;
    private final GraphRelationRepository graphRelationRepository;
    private final GraphBuilderService graphBuilderService;
    private final VectorRetriever vectorRetriever;
    private final Driver neo4jDriver;

    @Value("${graphrag.enabled:false}")
    private boolean graphRagEnabled;

    @Value("${graphrag.neighbor.depth:2}")
    private int neighborDepth;

    @Value("${graphrag.topk:10}")
    private int graphTopK;

    @Value("${graphrag.rrf.k:60}")
    private int rrfK;

    /**
     * 仅获取图谱切片（不做与向量检索的融合）
     * 供 RagPipeline 进行三路 RRF 融合使用
     *
     * @param query 查询文本
     * @param kbIds 知识库ID列表
     * @return 图谱检索结果切片
     */
    public List<RetrievedChunk> getGraphChunks(String query, List<Long> kbIds) {
        if (!graphRagEnabled) {
            log.debug("[GraphRAG] 功能已关闭，跳过图谱检索");
            return Collections.emptyList();
        }

        log.info("[GraphRAG] 开始纯图谱检索: query='{}', kbIds={}", query, kbIds);
        long start = System.currentTimeMillis();

        try {
            // 1. 提取查询中的实体
            List<GraphBuilderService.ExtractedEntity> queryEntities = graphBuilderService.extractEntities(query);
            if (queryEntities.isEmpty()) {
                log.info("[GraphRAG] 查询中未提取到实体，跳过图谱检索");
                return Collections.emptyList();
            }

            // 2. 在 Neo4j 中查找匹配实体
            Set<GraphEntity> matchedEntities = new HashSet<>();
            for (GraphBuilderService.ExtractedEntity qe : queryEntities) {
                List<GraphEntity> byName = graphEntityRepository.findByNameContaining(qe.name());
                matchedEntities.addAll(byName);
            }

            // 3. 展开关联实体
            Set<GraphEntity> expandedEntities = new HashSet<>(matchedEntities);
            for (GraphEntity entity : matchedEntities) {
                if (entity.getId() != null) {
                    List<GraphEntity> related = graphEntityRepository.findRelatedEntities(entity.getId(),
                            Math.min(neighborDepth, 3));
                    expandedEntities.addAll(related);
                }
            }

            // 4. 构建子图切片
            List<RetrievedChunk> graphChunks = buildSubgraphChunks(expandedEntities, matchedEntities);

            log.info("[GraphRAG] 纯图谱检索完成: chunks={}, 耗时={}ms", graphChunks.size(),
                    System.currentTimeMillis() - start);
            return graphChunks;

        } catch (Exception e) {
            log.error("[GraphRAG] 图谱检索异常: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * 基于知识图谱的检索（内部自动与向量检索融合）
     *
     * @param query 查询文本
     * @param kbIds 知识库ID列表（null表示全库）
     * @param topK  返回Top-K结果
     * @return 检索结果切片
     */
    public List<RetrievedChunk> retrieve(String query, List<Long> kbIds, int topK) {
        if (!graphRagEnabled) {
            log.debug("[GraphRAG] 功能已关闭，跳过图谱检索");
            return Collections.emptyList();
        }

        log.info("[GraphRAG] 开始图谱检索: query='{}', kbIds={}, topK={}", query, kbIds, topK);
        long start = System.currentTimeMillis();

        try {
            // 1. 提取查询中的实体
            List<GraphBuilderService.ExtractedEntity> queryEntities = graphBuilderService.extractEntities(query);
            if (queryEntities.isEmpty()) {
                log.info("[GraphRAG] 查询中未提取到实体，跳过图谱检索");
                return Collections.emptyList();
            }
            log.info("[GraphRAG] 查询提取实体数量: {}", queryEntities.size());

            // 2. 在 Neo4j 中查找匹配实体（名称相似度匹配）
            Set<GraphEntity> matchedEntities = new HashSet<>();
            for (GraphBuilderService.ExtractedEntity qe : queryEntities) {
                List<GraphEntity> byName = graphEntityRepository.findByNameContaining(qe.name());
                matchedEntities.addAll(byName);
            }
            log.info("[GraphRAG] 名称匹配实体数量: {}", matchedEntities.size());

            // 3. 展开关联实体（1-3 跳邻居）
            Set<GraphEntity> expandedEntities = new HashSet<>(matchedEntities);
            for (GraphEntity entity : matchedEntities) {
                if (entity.getId() != null) {
                    List<GraphEntity> related = graphEntityRepository.findRelatedEntities(entity.getId(),
                            Math.min(neighborDepth, 3));
                    expandedEntities.addAll(related);
                }
            }
            log.info("[GraphRAG] 展开后实体数量: {}", expandedEntities.size());

            // 4. 构建子图上下文作为 RetrievedChunk
            List<RetrievedChunk> graphChunks = buildSubgraphChunks(expandedEntities, matchedEntities);

            // 5. 与向量检索结果融合（RRF）
            List<RetrievedChunk> vectorResults = vectorRetriever.retrieve(query, null, kbIds, topK);
            List<RetrievedChunk> fusedResults = fuseWithRRF(graphChunks, vectorResults, topK);

            log.info("[GraphRAG] 检索完成: 图谱={}, 向量={}, 融合={}, 耗时={}ms",
                    graphChunks.size(), vectorResults.size(), fusedResults.size(),
                    System.currentTimeMillis() - start);

            return fusedResults;

        } catch (Exception e) {
            log.error("[GraphRAG] 图谱检索异常，降级返回空结果: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * 获取实体间的推理路径
     *
     * @param sourceId 源实体ID
     * @param targetId 目标实体ID
     * @return 路径实体列表
     */
    public List<GraphEntity> getEntityPath(Long sourceId, Long targetId) {
        log.info("[GraphRAG] 查询实体路径: sourceId={}, targetId={}", sourceId, targetId);
        return graphEntityRepository.findShortestPath(sourceId, targetId);
    }

    /**
     * 解释实体间的关系路径（用于溯源）
     *
     * @param entityIds 实体ID路径
     * @return 关系解释文本
     */
    public String explainPath(List<Long> entityIds) {
        if (entityIds == null || entityIds.size() < 2) {
            return "路径实体不足，无法解释";
        }

        StringBuilder explanation = new StringBuilder("关系路径解释：\n");
        try (Session session = neo4jDriver.session()) {
            for (int i = 0; i < entityIds.size() - 1; i++) {
                Long fromId = entityIds.get(i);
                Long toId = entityIds.get(i + 1);

                String cypher = """
                        MATCH (a:Entity)-[r]->(b:Entity)
                        WHERE id(a) = $fromId AND id(b) = $toId
                        RETURN a.name AS fromName, b.name AS toName, type(r) AS relType, r.confidence AS confidence
                        """;

                var result = session.run(cypher, Map.of("fromId", fromId, "toId", toId));
                if (result.hasNext()) {
                    Record record = result.next();
                    explanation.append(String.format("  %s → [%s] → %s (置信度: %.2f)\n",
                            record.get("fromName").asString(),
                            record.get("relType").asString(),
                            record.get("toName").asString(),
                            record.get("confidence").asDouble(0.0)));
                } else {
                    // 尝试反向查询
                    String reverseCypher = """
                            MATCH (a:Entity)-[r]->(b:Entity)
                            WHERE id(a) = $toId AND id(b) = $fromId
                            RETURN a.name AS fromName, b.name AS toName, type(r) AS relType, r.confidence AS confidence
                            """;
                    var reverseResult = session.run(reverseCypher, Map.of("fromId", fromId, "toId", toId));
                    if (reverseResult.hasNext()) {
                        Record record = reverseResult.next();
                        explanation.append(String.format("  %s ← [%s] ← %s (置信度: %.2f)\n",
                                record.get("toName").asString(),
                                record.get("relType").asString(),
                                record.get("fromName").asString(),
                                record.get("confidence").asDouble(0.0)));
                    }
                }
            }
        }

        return explanation.toString();
    }

    /**
     * 构建子图切片
     */
    private List<RetrievedChunk> buildSubgraphChunks(Set<GraphEntity> expandedEntities, Set<GraphEntity> matchedEntities) {
        List<RetrievedChunk> chunks = new ArrayList<>();

        // 为每个实体创建切片
        for (GraphEntity entity : expandedEntities) {
            RetrievedChunk chunk = new RetrievedChunk();
            chunk.setId("graph-" + entity.getId());
            chunk.setContent(formatEntityContext(entity, matchedEntities.contains(entity)));
            chunk.setCategory(entity.getType() != null ? entity.getType().name() : "UNKNOWN");
            chunk.setContentType("graph_entity");
            chunk.setSource(RetrievedChunk.Source.GRAPH);
            chunk.setScore(matchedEntities.contains(entity) ? 0.9f : 0.6f);
            chunks.add(chunk);
        }

        // 为关系创建切片（取前 graphTopK 个）
        if (!expandedEntities.isEmpty()) {
            List<GraphRelation> relations = fetchRelationsAmong(expandedEntities);
            for (int i = 0; i < Math.min(relations.size(), graphTopK); i++) {
                GraphRelation rel = relations.get(i);
                RetrievedChunk chunk = new RetrievedChunk();
                chunk.setId("graph-rel-" + rel.getId());
                chunk.setContent(formatRelationContext(rel));
                chunk.setCategory("RELATION");
                chunk.setContentType("graph_relation");
                chunk.setSource(RetrievedChunk.Source.GRAPH);
                chunk.setScore((float) rel.getConfidence());
                chunks.add(chunk);
            }
        }

        return chunks;
    }

    private List<GraphRelation> fetchRelationsAmong(Set<GraphEntity> entities) {
        Set<Long> entityIds = entities.stream()
                .map(GraphEntity::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<GraphRelation> relations = new ArrayList<>();
        try (Session session = neo4jDriver.session()) {
            String cypher = """
                    MATCH (a:Entity)-[r]->(b:Entity)
                    WHERE id(a) IN $entityIds AND id(b) IN $entityIds
                    RETURN a, r, b
                    LIMIT $limit
                    """;
            var result = session.run(cypher, Map.of(
                    "entityIds", new ArrayList<>(entityIds),
                    "limit", graphTopK * 2
            ));
            while (result.hasNext()) {
                Record record = result.next();
                GraphRelation rel = new GraphRelation();
                rel.setId(record.get("r").asRelationship().id());
                rel.setConfidence(record.get("r").asRelationship().get("confidence").asDouble(0.5));
                relations.add(rel);
            }
        }
        return relations;
    }

    private String formatEntityContext(GraphEntity entity, boolean isMatched) {
        StringBuilder sb = new StringBuilder();
        sb.append("实体：").append(entity.getName());
        if (entity.getType() != null) {
            sb.append("（类型：").append(entity.getType().name()).append("）");
        }
        if (isMatched) {
            sb.append(" [查询命中]");
        }
        if (entity.getProperties() != null && !entity.getProperties().isEmpty()) {
            sb.append("；属性：").append(entity.getProperties());
        }
        return sb.toString();
    }

    private String formatRelationContext(GraphRelation relation) {
        StringBuilder sb = new StringBuilder();
        sb.append("关系：");
        if (relation.getSourceEntity() != null) {
            sb.append(relation.getSourceEntity().getName());
        }
        sb.append(" → ");
        if (relation.getRelationType() != null) {
            sb.append("[").append(relation.getRelationType().name()).append("]");
        }
        sb.append(" → ");
        if (relation.getTargetEntity() != null) {
            sb.append(relation.getTargetEntity().getName());
        }
        sb.append("（置信度：").append(String.format("%.2f", relation.getConfidence())).append("）");
        return sb.toString();
    }

    /**
     * RRF 融合：图谱结果与向量结果融合
     */
    private List<RetrievedChunk> fuseWithRRF(List<RetrievedChunk> graphChunks,
                                              List<RetrievedChunk> vectorChunks,
                                              int topN) {
        Map<String, RetrievedChunk> chunkMap = new LinkedHashMap<>();
        Map<String, Double> rrfScores = new HashMap<>();

        // 图谱路 RRF 贡献
        for (int rank = 0; rank < graphChunks.size(); rank++) {
            RetrievedChunk chunk = graphChunks.get(rank);
            String key = chunk.getId() != null ? chunk.getId()
                    : chunk.getContent().substring(0, Math.min(50, chunk.getContent().length()));
            double rrfScore = 1.0 / (rrfK + rank + 1);
            chunkMap.putIfAbsent(key, chunk);
            rrfScores.merge(key, rrfScore, Double::sum);
        }

        // 向量路 RRF 贡献
        for (int rank = 0; rank < vectorChunks.size(); rank++) {
            RetrievedChunk chunk = vectorChunks.get(rank);
            String key = chunk.getId() != null ? chunk.getId()
                    : chunk.getContent().substring(0, Math.min(50, chunk.getContent().length()));
            double rrfScore = 1.0 / (rrfK + rank + 1);
            if (!chunkMap.containsKey(key)) {
                chunkMap.put(key, chunk);
            } else {
                // 标记为混合来源
                chunkMap.get(key).setSource(RetrievedChunk.Source.HYBRID);
            }
            rrfScores.merge(key, rrfScore, Double::sum);
        }

        // 按 RRF 分数降序排序
        List<Map.Entry<String, Double>> sortedEntries = new ArrayList<>(rrfScores.entrySet());
        sortedEntries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        List<RetrievedChunk> fused = new ArrayList<>();
        for (int i = 0; i < Math.min(sortedEntries.size(), topN); i++) {
            String key = sortedEntries.get(i).getKey();
            RetrievedChunk chunk = chunkMap.get(key);
            chunk.setScore((float) (double) sortedEntries.get(i).getValue());
            chunk.setRrfRank(i + 1);
            fused.add(chunk);
        }

        log.info("[GraphRAG] RRF融合: 图谱={}, 向量={}, 融合后={}",
                graphChunks.size(), vectorChunks.size(), fused.size());
        return fused;
    }
}

package com.simon.agentcraft.graphrag.repository;

import com.simon.agentcraft.graphrag.entity.GraphEntity;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 图实体数据访问层
 */
@Repository
public interface GraphEntityRepository extends Neo4jRepository<GraphEntity, Long> {

    /**
     * 按名称模糊查询实体
     */
    List<GraphEntity> findByNameContaining(String name);

    /**
     * 按类型查询实体
     */
    List<GraphEntity> findByType(GraphEntity.EntityType type);

    /**
     * 查找关联实体（深度优先，最多 3 跳）
     *
     * @param entityId 起始实体ID
     * @param depth    最大深度（1-3）
     * @return 关联实体列表
     */
    @Query("MATCH (e:Entity) WHERE id(e) = $entityId " +
            "MATCH (e)-[*1..$depth]-(related:Entity) " +
            "WHERE id(related) <> $entityId " +
            "RETURN DISTINCT related")
    List<GraphEntity> findRelatedEntities(Long entityId, int depth);

    /**
     * 查找两个实体之间的最短路径
     *
     * @param sourceId 源实体ID
     * @param targetId 目标实体ID
     * @return 路径上的实体列表（按顺序）
     */
    @Query("MATCH path = shortestPath((src:Entity)-[*]-(tgt:Entity)) " +
            "WHERE id(src) = $sourceId AND id(tgt) = $targetId " +
            "UNWIND nodes(path) AS node RETURN node")
    List<GraphEntity> findShortestPath(Long sourceId, Long targetId);

    /**
     * 根据名称精确查找实体
     */
    GraphEntity findByName(String name);
}

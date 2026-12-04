package com.simon.agentcraft.graphrag.repository;

import com.simon.agentcraft.graphrag.entity.GraphRelation;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 图关系数据访问层
 */
@Repository
public interface GraphRelationRepository extends Neo4jRepository<GraphRelation, Long> {

    /**
     * 按源实体ID查询关系
     */
    List<GraphRelation> findBySourceEntityId(Long sourceId);

    /**
     * 按关系类型查询
     */
    List<GraphRelation> findByRelationType(GraphRelation.RelationType type);
}

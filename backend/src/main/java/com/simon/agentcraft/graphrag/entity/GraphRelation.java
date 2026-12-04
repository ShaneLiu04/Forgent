package com.simon.agentcraft.graphrag.entity;

import lombok.Data;
import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

import java.util.HashMap;
import java.util.Map;

/**
 * 图关系边
 * 表示知识图谱中实体之间的关系
 */
@Data
@RelationshipProperties
public class GraphRelation {

    @Id
    @GeneratedValue
    private Long id;

    private GraphEntity sourceEntity;

    @TargetNode
    private GraphEntity targetEntity;

    private RelationType relationType;

    private double confidence;

    private Map<String, Object> properties = new HashMap<>();

    public enum RelationType {
        BELONGS_TO,
        WORKS_AT,
        LOCATED_IN,
        HAS_PART,
        IS_A,
        RELATED_TO,
        CAUSES
    }
}

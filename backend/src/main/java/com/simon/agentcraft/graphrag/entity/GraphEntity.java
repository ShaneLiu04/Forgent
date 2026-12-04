package com.simon.agentcraft.graphrag.entity;

import lombok.Data;
import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Property;

import java.util.HashMap;
import java.util.Map;

/**
 * 图实体节点
 * 表示知识图谱中的实体，如人、组织、地点、概念、事件、产品
 */
@Data
@Node("Entity")
public class GraphEntity {

    @Id
    @GeneratedValue
    private Long id;

    @Property("name")
    private String name;

    @Property("type")
    private EntityType type;

    @Property("properties")
    private Map<String, Object> properties = new HashMap<>();

    public enum EntityType {
        PERSON,
        ORGANIZATION,
        LOCATION,
        CONCEPT,
        EVENT,
        PRODUCT
    }
}

package com.simon.agentcraft.graphrag;

import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.neo4j.repository.config.EnableNeo4jRepositories;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Graph RAG 配置类
 * 配置 Neo4j 连接与图谱检索参数
 */
@Configuration
@EnableNeo4jRepositories(basePackages = "com.simon.agentcraft.graphrag.repository",
        transactionManagerRef = "neo4jTransactionManager")
@EnableTransactionManagement
public class GraphRagConfig {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GraphRagConfig.class);

    @Value("${neo4j.uri:bolt://localhost:7687}")
    private String neo4jUri;

    @Value("${neo4j.username:neo4j}")
    private String neo4jUsername;

    @Value("${neo4j.password:neo4j}")
    private String neo4jPassword;

    @Value("${graphrag.enabled:false}")
    private boolean graphRagEnabled;

    @Value("${graphrag.entity.confidence.threshold:0.5}")
    private double entityConfidenceThreshold;

    @Value("${graphrag.relation.confidence.threshold:0.3}")
    private double relationConfidenceThreshold;

    @Primary
    @Bean
    public Driver neo4jDriver() {
        log.info("[GraphRAG] 初始化 Neo4j Driver: uri={}, graphRagEnabled={}", neo4jUri, graphRagEnabled);
        return GraphDatabase.driver(neo4jUri, AuthTokens.basic(neo4jUsername, neo4jPassword));
    }
}

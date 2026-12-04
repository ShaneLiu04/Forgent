package com.simon.agentcraft.config;

import org.neo4j.driver.Driver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.neo4j.core.transaction.Neo4jTransactionManager;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * 显式声明事务管理器。
 *
 * <p>同时引入 JDBC 与 Spring Data Neo4j 时，两个自动配置都以 {@code @ConditionalOnMissingBean(TransactionManager)}
 * 竞争名为 {@code transactionManager} 的 Bean。Neo4j 先注册时，所有 {@code @Transactional} 的 MySQL 业务方法
 * 都会去开 Neo4j 会话——Neo4j 不可用即全部 500，可用时 MySQL 写入也不在事务内。</p>
 *
 * <p>因此：默认事务管理器固定为 MySQL；Neo4j 仓库使用独立的 {@code neo4jTransactionManager}。</p>
 */
@Configuration
public class TransactionManagerConfig {

    @Bean(name = "transactionManager")
    @Primary
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean(name = "neo4jTransactionManager")
    public Neo4jTransactionManager neo4jTransactionManager(Driver driver) {
        return new Neo4jTransactionManager(driver);
    }
}

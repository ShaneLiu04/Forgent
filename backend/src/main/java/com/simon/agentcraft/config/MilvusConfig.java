package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PreDestroy;

/**
 * Milvus 向量数据库配置
 * 将单例客户端改为基于 Apache Commons Pool2 的连接池管理
 */
@Slf4j
@Configuration
public class MilvusConfig {

    private MilvusClientPool milvusClientPool;

    @Bean
    public MilvusClientPool milvusClientPool(
            @Value("${milvus.host}") String host,
            @Value("${milvus.port}") Integer port) {
        this.milvusClientPool = new MilvusClientPool(host, port);
        return this.milvusClientPool;
    }

    @PreDestroy
    public void destroy() {
        if (milvusClientPool != null) {
            milvusClientPool.close();
        }
    }
}

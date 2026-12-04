package com.simon.agentcraft.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 缓存配置类
 *
 * <p>三级缓存体系配置：
 * <ul>
 *   <li>L1 Caffeine 本地缓存：配置类数据、AI 配置、Prompt 模板、工具元数据</li>
 *   <li>L2 Redis 分布式缓存：用户会话、消息历史、知识库元数据、频率缓存</li>
 *   <li>L3 MySQL / Milvus 持久化存储</li>
 * </ul>
 *
 * @author AgentCraft-Claw
 */
@Configuration
public class CacheConfig {

    /**
     * Caffeine 本地缓存（L1）
     *
     * <p>配置参数：
     * <ul>
     *   <li>maximumSize: 1000 条（防止内存膨胀）</li>
     *   <li>expireAfterWrite: 5 分钟（writeAfter 5 分钟）</li>
     *   <li>recordStats: 开启统计（用于监控）</li>
     * </ul>
     *
     * @return Caffeine Cache 实例
     */
    @Bean
    public Cache<String, Object> caffeineCache() {
        return Caffeine.newBuilder()
                .maximumSize(1000)
                .expireAfterWrite(Duration.ofMinutes(5))
                .recordStats()
                .build();
    }
}

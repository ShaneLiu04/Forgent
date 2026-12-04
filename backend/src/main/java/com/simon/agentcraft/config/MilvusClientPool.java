package com.simon.agentcraft.config;

import io.milvus.client.MilvusServiceClient;
import io.milvus.param.ConnectParam;
import io.milvus.param.R;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.pool2.BasePooledObjectFactory;
import org.apache.commons.pool2.PooledObject;
import org.apache.commons.pool2.impl.DefaultPooledObject;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

/**
 * Milvus 客户端连接池
 * 基于 Apache Commons Pool2 实现，提供连接复用、健康检查和自动回收能力
 */
@Slf4j
public class MilvusClientPool {

    private final GenericObjectPool<MilvusServiceClient> pool;

    /**
     * 构造连接池
     *
     * @param host Milvus 主机地址
     * @param port Milvus 端口
     */
    public MilvusClientPool(String host, int port) {
        GenericObjectPoolConfig<MilvusServiceClient> config = new GenericObjectPoolConfig<>();
        config.setMaxTotal(20);                    // 最大连接数
        config.setMaxIdle(10);                     // 最大空闲连接数
        config.setMinIdle(2);                    // 最小空闲连接数
        config.setMaxWaitMillis(5000);             // 最大等待时间（毫秒）
        config.setTestOnBorrow(true);            // 借用时验证连接有效性
        config.setTestWhileIdle(true);           // 空闲时验证连接有效性
        config.setTimeBetweenEvictionRunsMillis(30000); // 空闲连接扫描周期（30秒）
        config.setBlockWhenExhausted(true);      // 连接耗尽时阻塞等待（有界队列行为）

        this.pool = new GenericObjectPool<>(new MilvusClientFactory(host, port), config);
        log.info("Milvus 连接池初始化完成: host={}, port={}, maxTotal=20, maxIdle=10, minIdle=2, maxWaitMillis=5000",
                host, port);
    }

    /**
     * 从连接池借用 Milvus 客户端
     * 使用完毕后务必调用 {@link #returnClient(MilvusServiceClient)} 归还
     *
     * @return 可用的 MilvusServiceClient 实例
     * @throws RuntimeException 连接池耗尽时抛出
     */
    public MilvusServiceClient borrowClient() {
        try {
            MilvusServiceClient client = pool.borrowObject();
            log.debug("从 Milvus 连接池借用客户端成功，活跃数={}, 空闲数={}", pool.getNumActive(), pool.getNumIdle());
            return client;
        } catch (Exception e) {
            log.error("从 Milvus 连接池借用客户端失败: {}", e.getMessage());
            throw new RuntimeException("Milvus 连接池耗尽，无法获取客户端", e);
        }
    }

    /**
     * 归还 Milvus 客户端到连接池
     *
     * @param client 借用的 MilvusServiceClient 实例
     */
    public void returnClient(MilvusServiceClient client) {
        if (client == null) {
            return;
        }
        pool.returnObject(client);
        log.debug("归还 Milvus 客户端到连接池，活跃数={}, 空闲数={}", pool.getNumActive(), pool.getNumIdle());
    }

    /**
     * 关闭连接池，释放所有连接资源
     */
    public void close() {
        log.info("正在关闭 Milvus 连接池，当前活跃数={}, 空闲数={}", pool.getNumActive(), pool.getNumIdle());
        pool.close();
        log.info("Milvus 连接池已关闭");
    }

    /**
     * Milvus 客户端工厂，负责创建和销毁连接
     */
    private static class MilvusClientFactory extends BasePooledObjectFactory<MilvusServiceClient> {

        private final String host;
        private final int port;

        MilvusClientFactory(String host, int port) {
            this.host = host;
            this.port = port;
        }

        @Override
        public MilvusServiceClient create() throws Exception {
            log.debug("创建新的 Milvus 客户端连接: {}:{}", host, port);
            ConnectParam connectParam = ConnectParam.newBuilder()
                    .withHost(host)
                    .withPort(port)
                    .build();
            return new MilvusServiceClient(connectParam);
        }

        @Override
        public PooledObject<MilvusServiceClient> wrap(MilvusServiceClient client) {
            return new DefaultPooledObject<>(client);
        }

        @Override
        public boolean validateObject(PooledObject<MilvusServiceClient> p) {
            try {
                MilvusServiceClient client = p.getObject();
                // 通过获取服务器版本验证连接有效性
                R<io.milvus.grpc.GetVersionResponse> version = client.getVersion();
                boolean valid = version.getStatus() == R.Status.Success.getCode();
                if (!valid) {
                    log.warn("Milvus 连接健康检查失败: status={}, message={}", version.getStatus(), version.getMessage());
                } else {
                    log.debug("Milvus 服务器版本: {}", version.getData().getVersion());
                }
                return valid;
            } catch (Exception e) {
                log.warn("Milvus 连接健康检查异常: {}", e.getMessage());
                return false;
            }
        }

        @Override
        public void destroyObject(PooledObject<MilvusServiceClient> p) throws Exception {
            MilvusServiceClient client = p.getObject();
            try {
                client.close();
                log.debug("Milvus 客户端连接已销毁");
            } catch (Exception e) {
                log.warn("销毁 Milvus 客户端连接时发生异常: {}", e.getMessage());
            }
        }
    }
}

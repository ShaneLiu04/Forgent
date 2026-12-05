package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * LLM HTTP 连接池配置
 * 使用 Apache HttpClient 5 的 PoolingHttpClientConnectionManager 管理 HTTP 连接复用
 */
@Slf4j
@Configuration
public class HttpConnectionPoolConfig {

    /**
     * 配置 Apache HttpClient 5 连接池管理器
     *
     * @return PoolingHttpClientConnectionManager 实例
     */
    @Bean
    public PoolingHttpClientConnectionManager httpClientConnectionManager() {
        PoolingHttpClientConnectionManager connectionManager = new PoolingHttpClientConnectionManager();
        connectionManager.setMaxTotal(200);           // 整个连接池最大连接数
        connectionManager.setDefaultMaxPerRoute(50); // 每个路由（目标主机）最大连接数
        log.info("Apache HttpClient 5 连接池初始化完成: maxTotal=200, maxPerRoute=50");
        return connectionManager;
    }

    /**
     * 配置使用连接池的 CloseableHttpClient
     *
     * @param connectionManager 连接池管理器
     * @return CloseableHttpClient 实例
     */
    @Bean
    public CloseableHttpClient httpClient(PoolingHttpClientConnectionManager connectionManager) {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.of(10, TimeUnit.SECONDS))             // TCP 建连超时
                .setConnectionRequestTimeout(Timeout.of(10, TimeUnit.SECONDS))  // 从连接池获取连接超时
                .setResponseTimeout(Timeout.of(60, TimeUnit.SECONDS))           // 响应读取超时
                .build();

        CloseableHttpClient client = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .evictIdleConnections(Timeout.of(30, TimeUnit.SECONDS))       // 自动驱逐空闲连接
                .build();

        log.info("CloseableHttpClient 已配置使用连接池: connectionTimeout=10s, socketTimeout=60s");
        return client;
    }

    /**
     * 用于外部不可信 URL（OpenClaw 回调、Agent 互联）的 HTTP 客户端。
     * 关闭自动重定向，避免 SafeUrlValidator 校验后被 302 到内网地址绕过。
     */
    @Bean("safeHttpClient")
    public CloseableHttpClient safeHttpClient(PoolingHttpClientConnectionManager connectionManager) {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.of(10, TimeUnit.SECONDS))
                .setConnectionRequestTimeout(Timeout.of(10, TimeUnit.SECONDS))
                .setResponseTimeout(Timeout.of(30, TimeUnit.SECONDS))
                .build();

        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableRedirectHandling()
                .evictIdleConnections(Timeout.of(30, TimeUnit.SECONDS))
                .build();
    }
}

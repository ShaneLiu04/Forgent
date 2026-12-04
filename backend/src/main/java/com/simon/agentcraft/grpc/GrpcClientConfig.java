package com.simon.agentcraft.grpc;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;

/**
 * gRPC 客户端配置
 * 配置 ManagedChannel、负载均衡、重试策略与健康检查
 */
@Slf4j
@Configuration
public class GrpcClientConfig {

    @Value("${grpc.ai-service.host:localhost}")
    private String host;

    @Value("${grpc.ai-service.port:50051}")
    private int port;

    @Value("${grpc.ai-service.max-retry:3}")
    private int maxRetryAttempts;

    @Value("${grpc.ai-service.health-check-interval-sec:30}")
    private long healthCheckIntervalSec;

    private ManagedChannel sharedChannel;
    private java.util.concurrent.ScheduledExecutorService healthCheckScheduler;

    /**
     * 创建 gRPC 阻塞 Stub（带负载均衡配置）
     */
    public AiServiceGrpc.AiServiceBlockingStub createBlockingStub(String host, int port) {
        this.sharedChannel = ManagedChannelBuilder
                .forAddress(host, port)
                .usePlaintext() // 生产环境应使用 TLS
                .defaultLoadBalancingPolicy("round_robin")
                .enableRetry()
                .build();

        log.info("[gRPC Config] 创建 ManagedChannel: {}:{}, loadBalancer=round_robin",
                host, port);

        // 启动健康检查定时任务
        startHealthCheck();

        return AiServiceGrpc.newBlockingStub(sharedChannel);
    }

    /**
     * 定期 ping 服务健康状态（通过发送轻量级请求）
     */
    private void startHealthCheck() {
        healthCheckScheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "grpc-health-check");
            t.setDaemon(true);
            return t;
        });

        healthCheckScheduler.scheduleAtFixedRate(() -> {
            try {
                if (sharedChannel != null && !sharedChannel.isShutdown()) {
                    io.grpc.ConnectivityState state = sharedChannel.getState(true);
                    log.debug("[gRPC Health] 通道状态: {}", state);
                }
            } catch (Exception e) {
                log.warn("[gRPC Health] 健康检查失败: {}", e.getMessage());
            }
        }, healthCheckIntervalSec, healthCheckIntervalSec, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (healthCheckScheduler != null) {
            healthCheckScheduler.shutdownNow();
        }
        if (sharedChannel != null) {
            log.info("[gRPC Config] 关闭 ManagedChannel");
            sharedChannel.shutdown();
            try {
                if (!sharedChannel.awaitTermination(5, TimeUnit.SECONDS)) {
                    sharedChannel.shutdownNow();
                }
            } catch (InterruptedException e) {
                sharedChannel.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}

package com.simon.agentcraft.worker;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Worker 进程配置 Profile
 * <p>
 * 标记当前运行环境为 worker 模式（profile: worker）。
 * 在 Worker 模式下只启动：RabbitMQ 消费者、数据库连接、Redis 连接、Milvus 连接。
 * 不启动：Web Server（Tomcat 端口 -1）、Controller、Security Filter、SSE Emitter。
 * </p>
 */
@Configuration
@Profile("worker")
public class WorkerProfile {

    // Worker 模式标识配置类
    // 其他需要仅在 Worker 模式下启用的 Bean 可在此类中定义
}

package com.simon.agentcraft.worker;

import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Worker 进程独立启动类
 * <p>
 * 与主应用共用代码，但不同启动类。Worker 模式下：
 * <ul>
 *   <li>禁用 Web Server（Tomcat 端口 -1）</li>
 *   <li>不加载 Security Filter 和 Controller</li>
 *   <li>只启动 RabbitMQ 消费者、数据库连接、Redis 连接、Milvus 连接</li>
 * </ul>
 */
@Slf4j
@SpringBootApplication(exclude = {
        SecurityAutoConfiguration.class,
        SecurityFilterAutoConfiguration.class
})
@ComponentScan(basePackages = "com.simon.agentcraft")
@MapperScan({"com.simon.agentcraft.mapper", "com.simon.agentcraft.techblog.mapper", "com.simon.agentcraft.abtest.mapper"})
@EnableAsync
@EnableScheduling
public class WorkerApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(WorkerApplication.class);
        // 禁用 Web 服务器
        app.setWebApplicationType(WebApplicationType.NONE);
        // 激活 worker profile
        app.setAdditionalProfiles("worker");
        app.run(args);
        log.info("[WorkerApplication] Worker 进程启动完成");
    }
}

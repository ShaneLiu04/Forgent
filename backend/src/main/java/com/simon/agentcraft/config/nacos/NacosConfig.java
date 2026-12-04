package com.simon.agentcraft.config.nacos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.exception.NacosException;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Properties;

/**
 * Nacos 配置中心
 * 初始化 Nacos ConfigService，提供配置读取和发布能力
 * 支持命名空间、分组、认证等配置
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "nacos", name = "enabled", havingValue = "true")
public class NacosConfig {

    @Value("${nacos.server-addr:localhost:8848}")
    private String serverAddr;

    @Value("${nacos.namespace:}")
    private String namespace;

    @Value("${nacos.group:DEFAULT_GROUP}")
    @Getter
    private String group;

    @Value("${nacos.username:}")
    private String username;

    @Value("${nacos.password:}")
    private String password;

    @Value("${nacos.config.data-id:agentcraft-config}")
    @Getter
    private String dataId;

    @Value("${nacos.config.timeout:3000}")
    private int timeout;

    private ConfigService configService;

    @Bean
    public ConfigService configService() throws NacosException {
        Properties properties = new Properties();
        properties.put("serverAddr", serverAddr);
        if (namespace != null && !namespace.trim().isEmpty()) {
            properties.put("namespace", namespace.trim());
        }
        if (username != null && !username.trim().isEmpty()) {
            properties.put("username", username.trim());
            properties.put("password", password);
        }
        properties.put("configTimeout", String.valueOf(timeout));

        this.configService = NacosFactory.createConfigService(properties);
        log.info("[NacosConfig] Nacos ConfigService 初始化成功: serverAddr={}, namespace={}, group={}, dataId={}",
                serverAddr, namespace, group, dataId);
        return this.configService;
    }

    @PreDestroy
    public void shutdown() {
        if (configService != null) {
            try {
                configService.shutDown();
                log.info("[NacosConfig] Nacos ConfigService 已关闭");
            } catch (Exception e) {
                log.warn("[NacosConfig] Nacos ConfigService 关闭异常: {}", e.getMessage());
            }
        }
    }
}

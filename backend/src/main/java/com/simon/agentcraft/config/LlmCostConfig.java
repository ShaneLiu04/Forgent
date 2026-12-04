package com.simon.agentcraft.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * LLM 成本配置启用类
 */
@Configuration
@EnableConfigurationProperties(LlmCostProperties.class)
public class LlmCostConfig {
}

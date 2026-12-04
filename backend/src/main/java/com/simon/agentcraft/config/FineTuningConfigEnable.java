package com.simon.agentcraft.config;

import com.simon.agentcraft.training.FineTuningConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 微调配置启用类
 */
@Configuration
@EnableConfigurationProperties(FineTuningConfig.class)
public class FineTuningConfigEnable {
}

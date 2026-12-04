package com.simon.agentcraft.service.alert;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * 告警通道配置。
 */
@Configuration
@EnableConfigurationProperties(AlertChannelProperties.class)
public class AlertChannelConfig {

    /**
     * 告警通道专用 RestTemplate，5 秒连接 / 10 秒读取超时，避免阻塞告警处理线程。
     */
    @Bean
    public RestTemplate alertRestTemplate(RestTemplateBuilder builder) {
        return builder
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofSeconds(10))
                .build();
    }
}

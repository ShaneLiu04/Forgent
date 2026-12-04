package com.simon.agentcraft.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableConfigurationProperties(WebSearchProperties.class)
public class WebSearchConfig {

    @Bean
    public RestTemplate webSearchRestTemplate(RestTemplateBuilder builder,
                                              WebSearchProperties properties) {
        return builder
                .connectTimeout(properties.getTimeout())
                .readTimeout(properties.getTimeout())
                .build();
    }
}

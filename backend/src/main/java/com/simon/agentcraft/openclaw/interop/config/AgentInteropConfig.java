package com.simon.agentcraft.openclaw.interop.config;

import com.simon.agentcraft.openclaw.interop.AgentInteropProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestTemplate;

/**
 * Agent 间协作配置类
 *
 * <p>配置 RestTemplate 超时参数、委托超时、心跳间隔、重试次数、回调 URL 前缀等。</p>
 */
@Slf4j
@Configuration
@EnableScheduling
@EnableConfigurationProperties(AgentInteropProperties.class)
@RequiredArgsConstructor
public class AgentInteropConfig {

    private final AgentInteropProperties properties;

    @Bean
    public RestTemplate interopRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.getConnectTimeoutMs());
        factory.setReadTimeout((int) properties.getMaxDelegateTimeoutMs());
        return new RestTemplate(factory);
    }
}

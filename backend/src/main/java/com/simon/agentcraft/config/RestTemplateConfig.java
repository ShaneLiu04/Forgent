package com.simon.agentcraft.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * RestTemplate 全局配置
 * 使用 Apache HttpClient 5 连接池，替代默认的 SimpleClientHttpRequestFactory
 */
@Slf4j
@Configuration
public class RestTemplateConfig {

    /**
     * 通用 RestTemplate，使用 Apache HttpClient 5 连接池。
     * 用于 OpenClaw 回调、健康检查、LLM HTTP 调用等内部 HTTP 调用。
     *
     * @param httpClient 连接池版本的 CloseableHttpClient
     * @return 配置连接池的 RestTemplate
     */
    @Bean
    public RestTemplate restTemplate(@Qualifier("httpClient") CloseableHttpClient httpClient) {
        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(httpClient);
        RestTemplate restTemplate = new RestTemplate(factory);
        log.info("RestTemplate 已配置使用 Apache HttpClient 5 连接池");
        return restTemplate;
    }

    /**
     * 访问用户可控地址（回调、Agent 端点）时使用：不跟随重定向，避免 SSRF 校验被绕过。
     */
    @Bean("safeRestTemplate")
    public RestTemplate safeRestTemplate(@Qualifier("safeHttpClient") CloseableHttpClient httpClient) {
        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(httpClient);
        return new RestTemplate(factory);
    }
}

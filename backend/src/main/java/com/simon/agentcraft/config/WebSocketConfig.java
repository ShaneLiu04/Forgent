package com.simon.agentcraft.config;

import com.simon.agentcraft.controller.SpeechWebSocketServer;
import com.simon.agentcraft.common.utils.JwtUtils;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import com.simon.agentcraft.collab.YjsWebSocketHandler;

/**
 * WebSocket 配置 - 同时支持 JSR-356 @ServerEndpoint 和 Spring WebSocketHandler
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final JwtUtils jwtUtils;
    private final YjsWebSocketHandler yjsWebSocketHandler;

    @Value("${llm.api-key}")
    private String apiKey;

    /**
     * 注册所有 @ServerEndpoint 端点
     */
    @Bean
    public ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }

    /**
     * 注册 Spring WebSocket 处理器（Yjs 协作）
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(yjsWebSocketHandler, "/ws/collab/{kbId}")
                .setAllowedOrigins("*")
                .addInterceptors(new HandshakeInterceptor() {
                    @Override
                    public boolean beforeHandshake(org.springframework.http.server.ServerHttpRequest request,
                                                     org.springframework.http.server.ServerHttpResponse response,
                                                     org.springframework.web.socket.WebSocketHandler wsHandler,
                                                     Map<String, Object> attributes) {
                        log.debug("WebSocket 握手请求: {}", request.getURI());
                        return true;
                    }
                    @Override
                    public void afterHandshake(org.springframework.http.server.ServerHttpRequest request,
                                               org.springframework.http.server.ServerHttpResponse response,
                                               org.springframework.web.socket.WebSocketHandler wsHandler,
                                               Exception exception) {
                        // 握手后无需处理
                    }
                });
    }

    /**
     * 将 Spring Bean 注入到 @ServerEndpoint（容器创建，非 Spring 管理，用静态字段）
     */
    @PostConstruct
    public void initSpeechWebSocket() {
        SpeechWebSocketServer.jwtUtils = jwtUtils;
        SpeechWebSocketServer.apiKey = apiKey;
        SpeechWebSocketServer.okHttpClient = new OkHttpClient.Builder()
                .readTimeout(10, TimeUnit.MINUTES)
                .connectTimeout(15, TimeUnit.SECONDS)
                .build();
    }
}

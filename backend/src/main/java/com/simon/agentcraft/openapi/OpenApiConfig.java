package com.simon.agentcraft.openapi;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 配置类
 * <p>配置 API 分组、认证方式（JWT Bearer + API Key）及全局参数。</p>
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "AgentCraft-Claw API",
                version = "v2",
                description = "AgentCraft-Claw 智能知识系统 OpenAPI 文档",
                contact = @Contact(name = "AgentCraft Team", email = "support@agentcraft.com"),
                license = @License(name = "MIT", url = "https://opensource.org/licenses/MIT")
        ),
        servers = {
                @Server(url = "http://localhost:8080", description = "本地开发环境"),
                @Server(url = "https://api.agentcraft.com", description = "生产环境")
        },
        security = @SecurityRequirement(name = "bearerAuth")
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "JWT 认证（通过 /api/user/login 获取）"
)
@SecurityScheme(
        name = "apiKeyAuth",
        type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.HEADER,
        paramName = "X-API-Key",
        description = "API Key 认证（通过管理员后台生成）"
)
public class OpenApiConfig {

    /**
     * RAG 检索分组
     */
    @Bean
    public GroupedOpenApi ragApi() {
        return GroupedOpenApi.builder()
                .group("RAG")
                .displayName("RAG 检索")
                .pathsToMatch("/api/v2/chat/**", "/api/craft/**")
                .build();
    }

    /**
     * Craft 任务分组
     */
    @Bean
    public GroupedOpenApi craftApi() {
        return GroupedOpenApi.builder()
                .group("Craft")
                .displayName("Craft 任务")
                .pathsToMatch("/api/craft/**")
                .build();
    }

    /**
     * 知识库分组
     */
    @Bean
    public GroupedOpenApi knowledgeBaseApi() {
        return GroupedOpenApi.builder()
                .group("KnowledgeBase")
                .displayName("知识库")
                .pathsToMatch("/api/v2/kb/**")
                .build();
    }

    /**
     * 管理后台分组
     */
    @Bean
    public GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
                .group("Admin")
                .displayName("管理后台")
                .pathsToMatch("/api/v2/admin/**", "/api/admin/**")
                .build();
    }

    /**
     * 内部服务分组
     */
    @Bean
    public GroupedOpenApi internalApi() {
        return GroupedOpenApi.builder()
                .group("Internal")
                .displayName("内部服务")
                .pathsToMatch("/api/internal/**", "/actuator/**")
                .build();
    }
}

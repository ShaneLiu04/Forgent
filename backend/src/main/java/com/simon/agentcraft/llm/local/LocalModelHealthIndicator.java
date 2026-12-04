package com.simon.agentcraft.llm.local;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 本地模型服务健康指示器
 *
 * <p>实现 Spring Boot {@link HealthIndicator} 接口，在 /actuator/health 端点暴露
 * vLLM / Ollama / TGI 等本地模型服务的健康状态。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalModelHealthIndicator implements HealthIndicator {

    private final LocalModelManager localModelManager;
    private final LocalModelConfig localModelConfig;

    @Override
    public Health health() {
        if (!localModelConfig.isEnabled()) {
            return Health.up()
                    .withDetail("status", "DISABLED")
                    .withDetail("message", "本地模型支持未启用")
                    .build();
        }

        List<LocalModelConfig.ModelEntry> models = localModelConfig.getModels();
        if (models.isEmpty()) {
            return Health.up()
                    .withDetail("status", "NO_MODELS_CONFIGURED")
                    .withDetail("message", "未配置本地模型")
                    .build();
        }

        int healthy = 0;
        int total = 0;
        Health.Builder builder = Health.up();
        for (LocalModelConfig.ModelEntry entry : models) {
            if (!entry.isEnabled()) {
                continue;
            }
            total++;
            String baseUrl = entry.getBaseUrl() != null ? entry.getBaseUrl() : localModelConfig.getDefaultBaseUrl();
            boolean ok = localModelManager.ping(baseUrl);
            if (ok) {
                healthy++;
                builder.withDetail(entry.getName(), "UP (" + entry.getProvider() + ")");
            } else {
                builder.withDetail(entry.getName(), "DOWN (" + entry.getProvider() + " @ " + baseUrl + ")");
            }
        }

        builder.withDetail("healthyCount", healthy);
        builder.withDetail("totalCount", total);

        if (healthy == 0 && total > 0) {
            return Health.down()
                    .withDetail("status", "ALL_DOWN")
                    .withDetail("message", "所有本地模型服务不可达")
                    .build();
        }
        if (healthy < total) {
            builder.status("DEGRADED");
        }
        return builder.build();
    }
}

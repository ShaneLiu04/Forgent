package com.simon.agentcraft.llm.local.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.config.AiModelProviderType;
import com.simon.agentcraft.llm.local.LocalModelConfig;
import com.simon.agentcraft.llm.local.LocalModelManager;
import com.simon.agentcraft.llm.local.LocalModelHealthIndicator;
import com.simon.agentcraft.llm.local.TeiEmbeddingService;
import com.simon.agentcraft.entity.SysAiConfig;
import com.simon.agentcraft.mapper.SysAiConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 本地模型管理控制器
 *
 * <p>提供私有化模型（vLLM / Ollama / TEI）的 CRUD 管理、连通性测试和模型列表查询接口。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/admin/local-models")
@RequiredArgsConstructor
public class LocalModelController {

    private final LocalModelManager localModelManager;
    private final LocalModelConfig localModelConfig;
    private final LocalModelHealthIndicator localModelHealthIndicator;
    private final TeiEmbeddingService teiEmbeddingService;
    private final SysAiConfigMapper sysAiConfigMapper;
    private final AiConfigHolder aiConfigHolder;

    /**
     * GET /api/v2/admin/local-models — 列出已配置的本地模型
     */
    @GetMapping
    public Result<List<ModelInfoVO>> listModels() {
        List<ModelInfoVO> result = new ArrayList<>();
        for (LocalModelConfig.ModelEntry entry : localModelConfig.getModels()) {
            String baseUrl = entry.getBaseUrl() != null ? entry.getBaseUrl() : localModelConfig.getDefaultBaseUrl();
            boolean healthy = localModelManager.ping(baseUrl);
            result.add(new ModelInfoVO(
                    entry.getName(),
                    entry.getModelId(),
                    entry.getProvider(),
                    baseUrl,
                    entry.getTemperature(),
                    entry.getMaxTokens(),
                    entry.isEnabled(),
                    healthy
            ));
        }
        return Result.success(result);
    }

    /**
     * POST /api/v2/admin/local-models/test — 测试本地模型连通性
     */
    @PostMapping("/test")
    public Result<HealthTestVO> testConnection(@RequestBody TestConnectionDTO dto) {
        String baseUrl = dto.baseUrl() != null ? dto.baseUrl() : localModelConfig.getDefaultBaseUrl();
        boolean chatHealthy = localModelManager.ping(baseUrl);
        boolean teiHealthy = teiEmbeddingService.isHealthy();

        List<String> availableModels = chatHealthy ? localModelManager.getAvailableModels(baseUrl) : Collections.emptyList();

        HealthTestVO vo = new HealthTestVO(chatHealthy, teiHealthy, availableModels, baseUrl);
        log.info("[LocalModelController] 连通性测试: chat={}, tei={}, models={}, url={}",
                chatHealthy, teiHealthy, availableModels.size(), baseUrl);
        return Result.success(vo);
    }

    /**
     * POST /api/v2/admin/local-models — 添加本地模型配置（写入数据库 sys_ai_config）
     *
     * <p>将本地模型配置持久化到 sys_ai_config 表，并通过 AiConfigHolder 热加载。</p>
     */
    @PostMapping
    public Result<String> addModel(@RequestBody AddModelDTO dto) {
        if (dto.name() == null || dto.name().isBlank()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "模型名称不能为空");
        }
        if (dto.modelId() == null || dto.modelId().isBlank()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "modelId 不能为空");
        }

        String provider = dto.provider() != null ? dto.provider().toUpperCase() : "LOCAL";
        AiModelProviderType providerType = AiModelProviderType.fromString(provider);
        String baseUrl = dto.baseUrl() != null ? dto.baseUrl() : localModelConfig.getDefaultBaseUrl();

        // 写入 sys_ai_config（以 local_model_ 为前缀的键）
        String prefix = "local_model." + dto.modelId();
        saveOrUpdateConfig(prefix + ".name", dto.name(), "string", "llm");
        saveOrUpdateConfig(prefix + ".model_id", dto.modelId(), "string", "llm");
        saveOrUpdateConfig(prefix + ".provider", providerType.name(), "string", "llm");
        saveOrUpdateConfig(prefix + ".base_url", baseUrl, "string", "llm");
        saveOrUpdateConfig(prefix + ".temperature",
                dto.temperature() != null ? dto.temperature().toString() : "0.7", "float", "llm");
        saveOrUpdateConfig(prefix + ".max_tokens",
                dto.maxTokens() != null ? dto.maxTokens().toString() : "8192", "integer", "llm");
        saveOrUpdateConfig(prefix + ".enabled", "true", "string", "llm");

        // 预热模型
        localModelManager.loadModel(dto.modelId(), baseUrl);

        log.info("[LocalModelController] 添加本地模型配置: name={}, modelId={}, provider={}, url={}",
                dto.name(), dto.modelId(), providerType, baseUrl);
        return Result.success("本地模型配置已添加并持久化");
    }

    /**
     * DELETE /api/v2/admin/local-models/{id} — 删除本地模型配置
     *
     * <p>根据 modelId 删除 sys_ai_config 中对应配置。</p>
     */
    @DeleteMapping("/{id}")
    public Result<String> deleteModel(@PathVariable("id") String modelId) {
        String prefix = "local_model." + modelId;
        // 删除所有以该前缀开头的配置
        sysAiConfigMapper.delete(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysAiConfig>()
                        .likeRight(SysAiConfig::getConfigKey, prefix)
        );
        log.info("[LocalModelController] 删除本地模型配置: modelId={}", modelId);
        return Result.success("本地模型配置已删除");
    }

    /**
     * GET /api/v2/admin/local-models/health — 获取本地模型健康状态
     */
    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        org.springframework.boot.actuate.health.Health health = localModelHealthIndicator.health();
        Map<String, Object> map = new HashMap<>();
        map.put("status", health.getStatus().getCode());
        map.put("details", health.getDetails());
        return Result.success(map);
    }

    // ==================== 私有方法 ====================

    private void saveOrUpdateConfig(String key, String value, String valueType, String group) {
        SysAiConfig existing = sysAiConfigMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysAiConfig>()
                        .eq(SysAiConfig::getConfigKey, key)
        );
        if (existing != null) {
            existing.setConfigValue(value);
            existing.setValueType(valueType);
            sysAiConfigMapper.updateById(existing);
        } else {
            SysAiConfig config = new SysAiConfig();
            config.setConfigKey(key);
            config.setConfigValue(value);
            config.setValueType(valueType);
            config.setGroupName(group);
            config.setLabel(key);
            config.setDescription("本地模型配置: " + key);
            config.setDefaultValue(value);
            sysAiConfigMapper.insert(config);
        }
    }

    // ==================== DTO / VO ====================

    public record TestConnectionDTO(String baseUrl) {}

    public record AddModelDTO(String name, String modelId, String provider, String baseUrl,
                               Double temperature, Integer maxTokens) {}

    public record ModelInfoVO(String name, String modelId, String provider, String baseUrl,
                               Double temperature, Integer maxTokens, boolean enabled, boolean healthy) {}

    public record HealthTestVO(boolean chatHealthy, boolean teiHealthy, List<String> availableModels, String testedUrl) {}
}

package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.SysAiConfig;
import com.simon.agentcraft.entity.dto.AiConfigBatchUpdateDTO;
import com.simon.agentcraft.service.AiConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * AI 配置中心接口（仅管理员可访问，由 SecurityConfig /api/admin/** 规则保护）
 */
@RestController
@RequestMapping("/api/admin/ai-config")
@RequiredArgsConstructor
public class AiConfigController {

    private final AiConfigService aiConfigService;

    /** 可选对话模型列表 */
    private static final List<String> AVAILABLE_MODELS =
            List.of("qwen-turbo", "qwen-plus", "qwen-max", "qwen-max-longcontext",
                    "gpt-3.5-turbo", "gpt-4", "gpt-4-turbo", "claude-3-haiku", "claude-3-sonnet");

    /** 可选嵌入模型列表 */
    private static final List<String> AVAILABLE_EMBEDDING_MODELS =
            List.of("text-embedding-v3", "text-embedding-v2", "bge-large-zh-v1.5");

    /**
     * 查询全部配置（按分组）
     * GET /api/admin/ai-config/list
     */
    @GetMapping("/list")
    public Result<Map<String, List<SysAiConfig>>> list() {
        return Result.success(aiConfigService.getAllGrouped());
    }

    /**
     * 批量更新配置
     * PUT /api/admin/ai-config/batch
     * body: {"rag.vector_top_k": "15", "llm.model": "qwen-max"}
     */
    @PutMapping("/batch")
    public Result<Void> batchUpdate(@Valid @RequestBody AiConfigBatchUpdateDTO dto) {
        aiConfigService.batchUpdate(dto.getConfigs());
        return Result.success();
    }

    /**
     * 重置指定分组为默认值
     * POST /api/admin/ai-config/reset/{groupName}
     */
    @PostMapping("/reset/{groupName}")
    public Result<Void> resetGroup(@PathVariable String groupName) {
        aiConfigService.resetGroup(groupName);
        return Result.success();
    }

    /**
     * 重置全部配置为默认值
     * POST /api/admin/ai-config/reset-all
     */
    @PostMapping("/reset-all")
    public Result<Void> resetAll() {
        aiConfigService.resetAll();
        return Result.success();
    }

    /**
     * 获取可选模型列表（前端下拉用）
     * GET /api/admin/ai-config/models
     */
    @GetMapping("/models")
    public Result<List<String>> models() {
        return Result.success(AVAILABLE_MODELS);
    }

    /**
     * 获取可选嵌入模型列表（前端下拉用）
     * GET /api/admin/ai-config/embedding-models
     */
    @GetMapping("/embedding-models")
    public Result<List<String>> embeddingModels() {
        return Result.success(AVAILABLE_EMBEDDING_MODELS);
    }
}

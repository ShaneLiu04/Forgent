package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.dto.studio.AgentChatRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.CustomAgent;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.CustomAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 自定义 Agent 管理接口（仅创建者可访问）
 */
@RestController
@RequestMapping("/api/v2/studio/agents")
@RequiredArgsConstructor
@Tag(name = "Agent Studio", description = "自定义 Agent 与 Skills 管理")
@SecurityRequirement(name = "bearerAuth")
public class CustomAgentController {

    private final CustomAgentService customAgentService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "分页查询自定义 Agent")
    public Result<PageVO<CustomAgent>> list(
            @Parameter(description = "页码") @RequestParam(value = "page", defaultValue = "1") Integer page,
            @Parameter(description = "每页大小") @RequestParam(value = "size", defaultValue = "10") Integer size,
            @Parameter(description = "关键词") @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.success(customAgentService.page(userService.getCurrentUserId(), keyword, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取 Agent 详情")
    public Result<CustomAgent> getById(@Parameter(description = "Agent ID") @PathVariable Long id) {
        return Result.success(customAgentService.getOwned(id, userService.getCurrentUserId()));
    }

    @PostMapping
    @Operation(summary = "创建自定义 Agent")
    public Result<CustomAgent> create(@Valid @RequestBody CustomAgent agent) {
        return Result.success(customAgentService.create(agent, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新自定义 Agent")
    public Result<CustomAgent> update(@Parameter(description = "Agent ID") @PathVariable Long id,
                                      @Valid @RequestBody CustomAgent agent) {
        return Result.success(customAgentService.update(id, agent, userService.getCurrentUserId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除自定义 Agent")
    public Result<Void> delete(@Parameter(description = "Agent ID") @PathVariable Long id) {
        customAgentService.delete(id, userService.getCurrentUserId());
        return Result.success();
    }

    @GetMapping("/{id}/skills")
    @Operation(summary = "获取 Agent 已绑定 Skills")
    public Result<List<Skill>> listSkills(@Parameter(description = "Agent ID") @PathVariable Long id) {
        return Result.success(customAgentService.listSkills(id, userService.getCurrentUserId()));
    }

    @PostMapping("/{id}/skills")
    @Operation(summary = "绑定 Skills 到 Agent（整体替换）")
    public Result<Void> bindSkills(@Parameter(description = "Agent ID") @PathVariable Long id,
                                   @RequestBody List<Long> skillIds) {
        customAgentService.bindSkills(id, skillIds, userService.getCurrentUserId());
        return Result.success();
    }

    @PostMapping("/{id}/chat")
    @Operation(summary = "与 Agent 对话")
    public Result<StudioRunResult> chat(@Parameter(description = "Agent ID") @PathVariable Long id,
                                        @Valid @RequestBody AgentChatRequest request) {
        return Result.success(customAgentService.chat(id, request, userService.getCurrentUserId()));
    }
}

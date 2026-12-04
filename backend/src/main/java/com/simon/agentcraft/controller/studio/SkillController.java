package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.dto.studio.SkillRunRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.SkillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * Skills 市场接口
 */
@RestController
@RequestMapping("/api/v2/studio/skills")
@RequiredArgsConstructor
@Tag(name = "Skills", description = "可复用能力包：浏览、Fork、自建与运行")
@SecurityRequirement(name = "bearerAuth")
public class SkillController {

    private final SkillService skillService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "分页查询 Skills（内置 + 我的）")
    public Result<PageVO<Skill>> list(
            @Parameter(description = "all / builtin / mine") @RequestParam(value = "scope", defaultValue = "all") String scope,
            @Parameter(description = "分类") @RequestParam(value = "category", required = false) String category,
            @Parameter(description = "关键词") @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "page", defaultValue = "1") Integer page,
            @RequestParam(value = "size", defaultValue = "24") Integer size) {
        return Result.success(skillService.page(userService.getCurrentUserId(), scope, category, keyword, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取 Skill 详情")
    public Result<Skill> get(@PathVariable Long id) {
        return Result.success(skillService.getVisible(id, userService.getCurrentUserId()));
    }

    @PostMapping
    @Operation(summary = "创建 Skill")
    public Result<Skill> create(@RequestBody Skill skill) {
        return Result.success(skillService.create(skill, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新自己的 Skill")
    public Result<Skill> update(@PathVariable Long id, @RequestBody Skill skill) {
        return Result.success(skillService.update(id, skill, userService.getCurrentUserId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除自己的 Skill")
    public Result<Void> delete(@PathVariable Long id) {
        skillService.delete(id, userService.getCurrentUserId());
        return Result.success();
    }

    @PostMapping("/{id}/fork")
    @Operation(summary = "Fork 为自己的 Skill")
    public Result<Skill> fork(@PathVariable Long id) {
        return Result.success(skillService.fork(id, userService.getCurrentUserId()));
    }

    @PostMapping("/{id}/run")
    @Operation(summary = "运行 Skill")
    public Result<StudioRunResult> run(@PathVariable Long id, @Valid @RequestBody SkillRunRequest request) {
        return Result.success(skillService.run(id, request, userService.getCurrentUserId()));
    }
}

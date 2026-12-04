package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.studio.GeneratedOutput;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.GeneratedOutputService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 创作输出中心接口
 */
@RestController
@RequestMapping("/api/v2/studio/outputs")
@RequiredArgsConstructor
@Tag(name = "Output Center", description = "创作输出成果管理")
@SecurityRequirement(name = "bearerAuth")
public class GeneratedOutputController {

    private final GeneratedOutputService outputService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "分页查询输出成果")
    public Result<PageVO<GeneratedOutput>> list(
            @Parameter(description = "页码") @RequestParam(value = "page", defaultValue = "1") Integer page,
            @Parameter(description = "每页大小") @RequestParam(value = "size", defaultValue = "10") Integer size,
            @Parameter(description = "输出类型") @RequestParam(value = "outputType", required = false) String outputType,
            @Parameter(description = "关键词") @RequestParam(value = "keyword", required = false) String keyword) {
        Long userId = userService.getCurrentUserId();
        return Result.success(outputService.page(userId, outputType, keyword, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取输出详情")
    public Result<GeneratedOutput> getById(@Parameter(description = "输出 ID") @PathVariable Long id) {
        return Result.success(outputService.getOwned(id, userService.getCurrentUserId()));
    }

    @PostMapping
    @Operation(summary = "保存输出成果")
    public Result<GeneratedOutput> create(@Valid @RequestBody GeneratedOutput output) {
        return Result.success(outputService.create(output, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新输出成果")
    public Result<Void> update(@Parameter(description = "输出 ID") @PathVariable Long id,
                               @Valid @RequestBody GeneratedOutput output) {
        outputService.update(id, output, userService.getCurrentUserId());
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除输出成果")
    public Result<Void> delete(@Parameter(description = "输出 ID") @PathVariable Long id) {
        outputService.delete(id, userService.getCurrentUserId());
        return Result.success();
    }
}

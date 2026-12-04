package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.vo.studio.GrowthProfileVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.GrowthProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 个人成长画像接口（只统计当前用户自己的数据）
 */
@RestController
@RequestMapping("/api/v2/studio/growth")
@RequiredArgsConstructor
@Tag(name = "Growth", description = "个人成长画像")
@SecurityRequirement(name = "bearerAuth")
public class GrowthProfileController {

    private final GrowthProfileService growthProfileService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "成长画像统计")
    public Result<GrowthProfileVO> profile(
            @Parameter(description = "统计天数 7-180") @RequestParam(value = "days", defaultValue = "30") Integer days) {
        return Result.success(growthProfileService.profile(userService.getCurrentUserId(), days));
    }

    @PostMapping("/insight")
    @Operation(summary = "AI 解读画像")
    public Result<Map<String, String>> insight(@RequestParam(value = "days", defaultValue = "30") Integer days) {
        return Result.success(Map.of("markdown", growthProfileService.insight(userService.getCurrentUserId(), days)));
    }

    @PostMapping("/sync-memory")
    @Operation(summary = "把画像写入长期记忆（Craft 规划时召回）")
    public Result<Map<String, Object>> syncMemory(@RequestParam(value = "days", defaultValue = "30") Integer days) {
        return Result.success(growthProfileService.syncMemory(userService.getCurrentUserId(), days));
    }
}

package com.simon.agentcraft.controller;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.entity.dto.CraftAsyncRequestDTO;
import com.simon.agentcraft.entity.dto.CraftResumeRequestDTO;
import com.simon.agentcraft.mapper.CraftFeedbackMapper;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Craft Controller：任务工坊 API
 *
 * <p>提供 Forgent 核心任务接口，支持同步 SSE 流式和异步任务模式。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/craft")
@RequiredArgsConstructor
@Tag(name = "Craft 任务", description = "任务工坊执行、状态查询与反馈")
@SecurityRequirement(name = "bearerAuth")
public class CraftController {

    private final CraftEngine craftEngine;
    private final CraftMapper craftMapper;
    private final CraftFeedbackMapper craftFeedbackMapper;
    private final UserService userService;

    /**
     * 执行 Craft（SSE 流式返回）
     * GET /api/craft/stream?goal=xxx&kbIds=1,2,3
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "执行 Craft (SSE)", description = "SSE 流式执行 Craft 任务")
    public SseEmitter stream(
            @Parameter(description = "目标描述", required = true) @RequestParam String goal,
            @Parameter(description = "知识库ID列表") @RequestParam(required = false) List<Long> kbIds) {

        if (goal == null || goal.isBlank() || goal.length() > 8000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "goal 长度必须在 1-8000 字符之间");
        }
        if (kbIds != null && kbIds.size() > 50) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "kbIds 最多 50 个");
        }

        SseEmitter emitter = new SseEmitter(300_000L); // 5分钟超时
        Long userId = userService.getCurrentUserId();

        try {
            craftEngine.execute(userId.toString(), goal, kbIds, emitter);
        } catch (Exception e) {
            log.error("[CraftController] 执行失败: {}", e.getMessage());
            emitter.completeWithError(e);
        }

        return emitter;
    }

    /**
     * 异步执行 Craft（返回 Craft ID，通过 WebSocket/轮询获取结果）
     * POST /api/craft/async
     */
    @PostMapping("/async")
    @Operation(summary = "异步执行 Craft", description = "返回 Craft ID，通过轮询或 WebSocket 获取结果")
    public Result<String> asyncExecute(@Valid @RequestBody CraftAsyncRequestDTO request) {
        Long userId = userService.getCurrentUserId();
        String craftId = craftEngine.execute(userId.toString(), request.getGoal(), request.getKbIds(), null);
        return Result.success(craftId);
    }

    /**
     * 恢复暂停的 Craft（人机协作模式）
     * POST /api/craft/resume/{craftId}
     */
    @PostMapping("/resume/{craftId}")
    @Operation(summary = "恢复 Craft", description = "人机协作模式下恢复暂停的 Craft")
    public Result<Void> resume(@Parameter(description = "Craft ID") @PathVariable String craftId,
                               @Valid @RequestBody CraftResumeRequestDTO request) {
        if (!ownsCraft(craftId)) {
            return Result.error("Craft 不存在");
        }
        craftEngine.resume(craftId, request.getResponse());
        return Result.success();
    }

    /**
     * 查询 Craft 状态
     * GET /api/craft/{craftId}/status
     */
    @GetMapping("/{craftId}/status")
    @Operation(summary = "查询 Craft 状态", description = "获取 Craft 执行状态与基本信息")
    public Result<Map<String, Object>> getStatus(@Parameter(description = "Craft ID") @PathVariable String craftId) {
        Craft craft = craftMapper.selectByCraftId(craftId);
        if (craft == null || !Objects.equals(craft.getUserId(), userService.getCurrentUserId())) {
            return Result.error("Craft 不存在");
        }
        // 运行中的 Craft 没有 completeTime，Map.of 不接受 null
        Map<String, Object> status = new java.util.LinkedHashMap<>();
        status.put("craftId", craft.getCraftId());
        status.put("status", craft.getStatus());
        status.put("goal", craft.getGoal());
        status.put("createTime", craft.getCreateTime());
        status.put("completeTime", craft.getCompleteTime());
        return Result.success(status);
    }

    /**
     * 获取用户 Craft 历史列表
     * GET /api/craft/history
     */
    @GetMapping("/history")
    @Operation(summary = "Craft 历史列表", description = "获取当前用户的 Craft 执行历史")
    public Result<List<Craft>> getHistory() {
        Long userId = userService.getCurrentUserId();
        List<Craft> crafts = craftMapper.selectByUserId(userId);
        return Result.success(crafts);
    }

    /**
     * 提交 Craft 反馈
     * POST /api/craft/{craftId}/feedback
     */
    @PostMapping("/{craftId}/feedback")
    @Operation(summary = "提交 Craft 反馈", description = "对 Craft 执行结果进行评分与评论")
    public Result<Void> submitFeedback(@Parameter(description = "Craft ID") @PathVariable String craftId, @RequestBody Map<String, Object> request) {
        if (!ownsCraft(craftId)) {
            return Result.error("Craft 不存在");
        }
        Integer rating = request.get("rating") instanceof Number n ? n.intValue() : null;
        String comment = request.get("comment") instanceof String s ? s : null;
        if (rating == null || rating < 1 || rating > 5) {
            return Result.error("评分必须为 1-5");
        }
        if (comment != null && comment.length() > 1000) {
            return Result.error("评价内容不能超过 1000 个字符");
        }

        CraftFeedback feedback = new CraftFeedback();
        feedback.setCraftId(craftId);
        feedback.setUserId(userService.getCurrentUserId());
        feedback.setRating(rating);
        feedback.setComment(comment);
        feedback.setCreateTime(LocalDateTime.now());
        craftFeedbackMapper.insert(feedback);
        if (rating != null) {
            craftMapper.update(null, new LambdaUpdateWrapper<Craft>()
                    .eq(Craft::getCraftId, craftId)
                    .set(Craft::getUserRating, Math.max(1, Math.min(5, rating))));
        }

        log.info("[CraftController] 反馈已保存: craftId={} rating={}", craftId, rating);
        return Result.success();
    }

    /** 外部调用方发起的 Craft 不落库，此时不做归属判断，由 CraftEngine 自身校验状态。 */
    private boolean ownsCraft(String craftId) {
        Craft craft = craftMapper.selectByCraftId(craftId);
        return craft == null || Objects.equals(craft.getUserId(), userService.getCurrentUserId());
    }
}

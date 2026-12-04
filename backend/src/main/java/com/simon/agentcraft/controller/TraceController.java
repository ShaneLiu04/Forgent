package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.service.TraceService;
import com.simon.agentcraft.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 消息与 Craft 轨迹追踪控制器
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class TraceController {

    private final TraceService traceService;
    private final UserService userService;

    /**
     * 获取单条消息完整追踪信息
     * GET /api/v2/chat/trace/{messageId}
     */
    @GetMapping("/api/v2/chat/trace/{messageId}")
    public Result<Map<String, Object>> getMessageTrace(@PathVariable Long messageId) {
        Long userId = userService.getCurrentUserId();
        return Result.success(traceService.getMessageTrace(messageId, userId));
    }

    /**
     * 获取 Craft 执行轨迹
     * GET /api/craft/{craftId}/trace
     */
    @GetMapping("/api/craft/{craftId}/trace")
    public Result<Map<String, Object>> getCraftTrace(@PathVariable String craftId) {
        Long userId = userService.getCurrentUserId();
        return Result.success(traceService.getCraftTrace(craftId, userId));
    }
}

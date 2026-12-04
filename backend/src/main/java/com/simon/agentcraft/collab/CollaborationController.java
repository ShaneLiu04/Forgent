package com.simon.agentcraft.collab;

import com.simon.agentcraft.collab.config.CollabProperties;
import com.simon.agentcraft.collab.dto.CollabUserDTO;
import com.simon.agentcraft.common.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 协作 API 控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/collab")
@RequiredArgsConstructor
public class CollaborationController {

    private final CollaborationService collaborationService;
    private final CollabProperties collabProperties;

    /**
     * 获取文档当前状态（Base64 编码的 Yjs 状态）
     */
    @GetMapping("/{kbId}/state")
    public Result<Map<String, Object>> getState(@PathVariable String kbId) {
        if (!collabProperties.isEnabled()) {
            return Result.error("实时协作功能未启用");
        }
        byte[] state = collaborationService.getCurrentState(kbId);
        String base64State = state != null ? java.util.Base64.getEncoder().encodeToString(state) : "";
        Map<String, Object> result = Map.of(
                "kbId", kbId,
                "state", base64State,
                "hasState", state != null && state.length > 0
        );
        return Result.success(result);
    }

    /**
     * 获取在线用户列表
     */
    @GetMapping("/{kbId}/users")
    public Result<List<CollabUserDTO>> getOnlineUsers(@PathVariable String kbId) {
        if (!collabProperties.isEnabled()) {
            return Result.error("实时协作功能未启用");
        }
        List<CollabUserDTO> users = collaborationService.getOnlineUsers(kbId);
        return Result.success(users);
    }

    /**
     * 检查协作功能是否启用
     */
    @GetMapping("/enabled")
    public Result<Boolean> isEnabled() {
        return Result.success(collabProperties.isEnabled());
    }
}

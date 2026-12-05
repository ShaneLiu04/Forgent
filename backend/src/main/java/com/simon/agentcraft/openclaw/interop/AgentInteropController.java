package com.simon.agentcraft.openclaw.interop;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;

/**
 * Agent 间协作管理员接口
 *
 * <p>提供跨平台 Agent 注册管理、连通性测试和任务委托记录查询能力。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/admin/interop")
@RequiredArgsConstructor
public class AgentInteropController {

    private final AgentRegistryService registryService;
    private final AgentTaskDelegator taskDelegator;

    @Autowired
    @Qualifier("safeRestTemplate")
    private RestTemplate safeRestTemplate;

    /**
     * 查看所有已注册的外部 Agent
     */
    @GetMapping("/agents")
    public Result<List<AgentInteropProtocol.AgentRegistration>> listAgents() {
        List<AgentInteropProtocol.AgentRegistration> agents = registryService.listAll();
        return Result.success(agents);
    }

    /**
     * 测试与外部 Agent 的连通性
     */
    @PostMapping("/agents/test")
    public Result<Map<String, Object>> testAgentConnectivity(
            @RequestParam String agentId) {
        AgentInteropProtocol.AgentRegistration reg = registryService.getRegistration(agentId);
        if (reg == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "Agent 未找到: " + agentId);
        }

        boolean reachable = false;
        String error = null;
        try {
            com.simon.agentcraft.security.SafeUrlValidator.validate(reg.getEndpoint());
            ResponseEntity<Void> response = safeRestTemplate.exchange(
                    reg.getEndpoint(), org.springframework.http.HttpMethod.HEAD, null, Void.class);
            reachable = response.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            error = e.getMessage();
            log.warn("[AgentInteropController] 连通性测试失败: agentId={} endpoint={} error={}",
                    agentId, reg.getEndpoint(), error);
        }

        Map<String, Object> result = new java.util.HashMap<>();
        result.put("agentId", agentId);
        result.put("platform", reg.getPlatform());
        result.put("endpoint", reg.getEndpoint());
        result.put("reachable", reachable);
        result.put("status", reg.getStatus());
        if (error != null) {
            result.put("error", error);
        }

        return Result.success(result);
    }

    /**
     * 查看跨平台任务委托记录
     *
     * <p>返回当前挂起的任务列表和统计信息。</p>
     */
    @GetMapping("/tasks")
    public Result<Map<String, Object>> listTasks() {
        Map<String, Object> result = new java.util.HashMap<>();
        // 挂起任务数
        result.put("pendingCount", taskDelegator.getPendingTask("*").isPresent() ? 1 : 0);
        // 注：实际生产环境应记录到数据库或 Redis，此处为简化示例
        result.put("note", "任务委托记录需接入持久化存储（如 Redis Stream 或 MySQL）");
        return Result.success(result);
    }
}

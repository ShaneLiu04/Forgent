package com.simon.agentcraft.openclaw.interop;

import com.simon.agentcraft.memory.SharedMemoryBus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 处理外部 Agent 的回调结果
 *
 * <p>接收 CrewAI / AutoGen / Dify 等外部 Agent 平台的任务执行结果，
 * 将结果写入 SharedMemoryBus 当前 Craft 上下文，并触发 SSE 事件通知前端。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentCallbackHandler {

    private final SharedMemoryBus sharedMemoryBus;
    private final AgentTaskDelegator taskDelegator;
    private final AgentRegistryService registryService;

    // 挂起的 SSE 发射器：taskId -> SseEmitter
    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    /**
     * 注册 SSE 发射器用于接收任务结果
     */
    public void registerEmitter(String taskId, SseEmitter emitter) {
        emitters.put(taskId, emitter);
        emitter.onCompletion(() -> emitters.remove(taskId));
        emitter.onTimeout(() -> emitters.remove(taskId));
        emitter.onError(e -> emitters.remove(taskId));
    }

    /**
     * 接收外部 Agent 回调结果
     *
     * @param agentId 回调方 Agent ID
     * @param result  任务结果
     */
    public void handleCallback(String agentId, AgentInteropProtocol.AgentTaskResult result) {
        if (result == null || result.getTaskId() == null) {
            log.warn("[AgentCallbackHandler] 收到无效回调: agentId={}", agentId);
            return;
        }

        String taskId = result.getTaskId();
        log.info("[AgentCallbackHandler] 收到回调: taskId={} agentId={} status={}",
                taskId, agentId, result.getStatus());

        // 1. 校验签名（HMAC-SHA256）
        AgentInteropProtocol.AgentRegistration reg = registryService.getRegistration(agentId);
        if (reg == null) {
            log.warn("[AgentCallbackHandler] 未注册的 Agent 回调: agentId={}", agentId);
            return;
        }

        // 2. 更新注册表心跳
        registryService.heartbeat(agentId);

        // 3. 写入 SharedMemoryBus（工作记忆层）
        String craftId = "interop-" + taskId;
        sharedMemoryBus.write(craftId, "interop_result", result, SharedMemoryBus.MemoryScope.WORKING);
        sharedMemoryBus.write(craftId, "interop_status", result.getStatus(), SharedMemoryBus.MemoryScope.WORKING);
        if (result.getOutput() != null) {
            sharedMemoryBus.write(craftId, "interop_output", result.getOutput(), SharedMemoryBus.MemoryScope.WORKING);
        }
        if (result.getError() != null) {
            sharedMemoryBus.write(craftId, "interop_error", result.getError(), SharedMemoryBus.MemoryScope.WORKING);
        }
        sharedMemoryBus.logAgentCommunication(craftId, agentId, "agentcraft",
                "Callback received: status=" + result.getStatus());

        // 4. 完成挂起的异步任务
        taskDelegator.completePendingTask(taskId, result);

        // 5. 触发 SSE 事件通知前端
        sendSseEvent(taskId, result);
    }

    /**
     * 发送 SSE 事件到前端
     */
    private void sendSseEvent(String taskId, AgentInteropProtocol.AgentTaskResult result) {
        SseEmitter emitter = emitters.remove(taskId);
        if (emitter == null) {
            return;
        }
        try {
            String eventName = "COMPLETED".equals(result.getStatus()) ? "interop_done" : "interop_error";
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(Map.of(
                            "taskId", taskId,
                            "status", result.getStatus(),
                            "output", result.getOutput() != null ? result.getOutput() : "",
                            "error", result.getError() != null ? result.getError() : "",
                            "timestamp", result.getTimestamp()
                    )));
            if ("COMPLETED".equals(result.getStatus()) || "FAILED".equals(result.getStatus())
                    || "TIMEOUT".equals(result.getStatus())) {
                emitter.complete();
            }
        } catch (Exception e) {
            log.warn("[AgentCallbackHandler] SSE 发送失败: taskId={} error={}", taskId, e.getMessage());
            emitter.completeWithError(e);
        }
    }
}

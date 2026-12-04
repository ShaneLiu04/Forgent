package com.simon.agentcraft.openclaw.interop.adapter;

import com.simon.agentcraft.openclaw.interop.AgentInteropProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AutoGen 平台适配器
 *
 * <p>将 AgentCraft 任务转换为 AutoGen 的 GroupChat / ConversableAgent 格式，
 * 并解析 AutoGen 返回结果。</p>
 */
@Slf4j
@Component
public class AutoGenAdapter {

    /**
     * 将 AgentCraft 任务转换为 AutoGen GroupChat 请求格式
     *
     * <p>AutoGen HTTP API 期望的 Payload 格式示例：</p>
     * <pre>
     * {
     *   "message": "...",
     *   "group_chat": { "agents": [...], "max_turn": 10 },
     *   "context": { ... }
     * }
     * </pre>
     */
    public Map<String, Object> adapt(AgentInteropProtocol.AgentTask task) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("message", task.getGoal());
        payload.put("task_id", task.getTaskId());
        payload.put("source_platform", task.getSourcePlatform());
        payload.put("context", task.getContext() != null ? task.getContext() : Map.of());
        payload.put("group_chat", buildGroupChatConfig(task));
        payload.put("callback_url", task.getCallbackUrl());

        log.debug("[AutoGenAdapter] 转换任务: taskId={} -> AutoGen GroupChat 格式", task.getTaskId());
        return payload;
    }

    /**
     * 解析 AutoGen 返回结果
     */
    public AgentInteropProtocol.AgentTaskResult parse(Map<String, Object> response) {
        if (response == null) {
            return AgentInteropProtocol.AgentTaskResult.builder()
                    .status("FAILED")
                    .error("AutoGen 返回空响应")
                    .build();
        }

        String status = "COMPLETED";
        String output = null;
        String error = null;

        // AutoGen 返回的消息通常在 messages 数组或 output 字段中
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> messages = response.get("messages") instanceof List<?> m
                ? (List<Map<String, Object>>) m
                : new ArrayList<>();

        if (!messages.isEmpty()) {
            // 取最后一条消息作为输出
            Map<String, Object> lastMessage = messages.get(messages.size() - 1);
            output = lastMessage.get("content") != null ? lastMessage.get("content").toString() : null;
        }

        if (output == null) {
            output = response.get("output") != null ? response.get("output").toString() : null;
        }
        if (output == null) {
            output = response.get("result") != null ? response.get("result").toString() : null;
        }

        error = response.get("error") != null ? response.get("error").toString() : null;
        if (error != null && !error.isBlank()) {
            status = "FAILED";
        }

        @SuppressWarnings("unchecked")
        List<String> trace = response.get("trace") instanceof List<?> t
                ? (List<String>) t
                : new ArrayList<>();

        return AgentInteropProtocol.AgentTaskResult.builder()
                .status(status)
                .output(output)
                .error(error)
                .trace(trace)
                .metrics(Map.of(
                        "platform", "autogen",
                        "message_count", messages.size(),
                        "raw_response", response
                ))
                .build();
    }

    /**
     * 构建 GroupChat 配置
     */
    private Map<String, Object> buildGroupChatConfig(AgentInteropProtocol.AgentTask task) {
        Map<String, Object> assistant = new HashMap<>();
        assistant.put("name", "assistant");
        assistant.put("system_message", "你是一个从 AgentCraft 平台接收任务的智能助手，请认真完成任务。");
        assistant.put("llm_config", Map.of("model", "gpt-4", "temperature", 0.7));

        Map<String, Object> userProxy = new HashMap<>();
        userProxy.put("name", "user_proxy");
        userProxy.put("human_input_mode", "NEVER");
        userProxy.put("code_execution_config", false);

        Map<String, Object> config = new HashMap<>();
        config.put("agents", List.of(assistant, userProxy));
        config.put("max_turn", 10);
        config.put("speaker_selection_method", "auto");
        config.put("allow_repeat_speaker", false);

        return config;
    }
}

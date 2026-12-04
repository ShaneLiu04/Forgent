package com.simon.agentcraft.openclaw.interop.adapter;

import com.simon.agentcraft.openclaw.interop.AgentInteropProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dify 平台适配器
 *
 * <p>将 AgentCraft 任务转换为 Dify 的 Workflow / Chat API 格式，
 * 并解析 Dify 返回结果（支持流式 SSE）。</p>
 */
@Slf4j
@Component
public class DifyAdapter {

    /**
     * 将 AgentCraft 任务转换为 Dify Workflow 请求格式
     *
     * <p>Dify Workflow API 期望的 Payload 格式：</p>
     * <pre>
     * {
     *   "inputs": { "key": "value" },
     *   "response_mode": "blocking" | "streaming",
     *   "user": "user-id"
     * }
     * </pre>
     */
    public Map<String, Object> adapt(AgentInteropProtocol.AgentTask task) {
        Map<String, Object> inputs = new HashMap<>();
        inputs.put("goal", task.getGoal());
        inputs.put("taskId", task.getTaskId());
        inputs.put("sourcePlatform", task.getSourcePlatform());
        if (task.getContext() != null) {
            task.getContext().forEach((k, v) -> {
                if (v instanceof String || v instanceof Number || v instanceof Boolean) {
                    inputs.put(k, v);
                } else {
                    inputs.put(k, v.toString());
                }
            });
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("inputs", inputs);
        payload.put("response_mode", "blocking"); // 默认阻塞模式，同步轮询
        payload.put("user", task.getUserId() != null ? task.getUserId() : "agentcraft");
        payload.put("conversation_id", task.getCraftId());

        // 如果提供了回调地址，启用流式模式
        if (task.getCallbackUrl() != null && !task.getCallbackUrl().isBlank()) {
            payload.put("response_mode", "streaming");
        }

        log.debug("[DifyAdapter] 转换任务: taskId={} -> Dify Workflow 格式", task.getTaskId());
        return payload;
    }

    /**
     * 解析 Dify 返回结果
     *
     * <p>支持解析 Dify 的阻塞响应和流式事件。</p>
     */
    public AgentInteropProtocol.AgentTaskResult parse(Map<String, Object> response) {
        if (response == null) {
            return AgentInteropProtocol.AgentTaskResult.builder()
                    .status("FAILED")
                    .error("Dify 返回空响应")
                    .build();
        }

        String status = "COMPLETED";
        String output = null;
        String error = null;

        // Dify 阻塞响应格式：data -> outputs -> 字段
        Object dataObj = response.get("data");
        if (dataObj instanceof Map<?, ?> dataMap) {
            Object outputsObj = dataMap.get("outputs");
            if (outputsObj instanceof Map<?, ?> outputsMap) {
                output = outputsMap.get("text") != null ? outputsMap.get("text").toString() : null;
                if (output == null) {
                    output = outputsMap.get("result") != null ? outputsMap.get("result").toString() : null;
                }
                if (output == null) {
                    output = outputsMap.get("goal") != null ? outputsMap.get("goal").toString() : null;
                }
            }
            // 提取 LLM 节点的直接输出
            if (output == null) {
                output = dataMap.get("answer") != null ? dataMap.get("answer").toString() : null;
            }
        }

        // 流式事件格式：event = workflow_finished / message
        if (output == null) {
            output = response.get("answer") != null ? response.get("answer").toString() : null;
        }
        if (output == null) {
            output = response.get("text") != null ? response.get("text").toString() : null;
        }

        error = response.get("error") != null ? response.get("error").toString() : null;
        if (error == null && response.get("message") != null) {
            String msg = response.get("message").toString();
            if (msg.contains("error") || msg.contains("失败")) {
                error = msg;
            }
        }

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
                        "platform", "dify",
                        "raw_response", response
                ))
                .build();
    }

    /**
     * 解析 Dify 流式 SSE 事件
     */
    public AgentInteropProtocol.AgentTaskResult parseStreamEvent(String eventType, Map<String, Object> eventData) {
        if (eventData == null) {
            return null;
        }

        String status = "RUNNING";
        String output = null;

        switch (eventType) {
            case "workflow_started" -> {
                status = "RUNNING";
            }
            case "node_finished", "workflow_finished" -> {
                status = "COMPLETED";
                Object dataObj = eventData.get("data");
                if (dataObj instanceof Map<?, ?> dataMap) {
                    Object outputsObj = dataMap.get("outputs");
                    if (outputsObj instanceof Map<?, ?> outputsMap) {
                        output = outputsMap.get("text") != null ? outputsMap.get("text").toString() : null;
                    }
                }
            }
            case "message" -> {
                output = eventData.get("answer") != null ? eventData.get("answer").toString() : null;
            }
            case "error" -> {
                status = "FAILED";
                output = eventData.get("message") != null ? eventData.get("message").toString() : null;
            }
            default -> {
                log.debug("[DifyAdapter] 未处理的流式事件类型: {}", eventType);
            }
        }

        return AgentInteropProtocol.AgentTaskResult.builder()
                .status(status)
                .output(output)
                .build();
    }
}

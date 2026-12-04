package com.simon.agentcraft.openclaw.interop.adapter;

import com.simon.agentcraft.openclaw.interop.AgentInteropProtocol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CrewAI 平台适配器
 *
 * <p>将 AgentCraft 任务转换为 CrewAI 的 Crew / Kickoff 格式，
 * 并解析 CrewAI 返回结果。</p>
 */
@Slf4j
@Component
public class CrewAiAdapter {

    /**
     * 将 AgentCraft 任务转换为 CrewAI Kickoff 请求格式
     *
     * <p>CrewAI HTTP API 期望的 Payload 格式示例：</p>
     * <pre>
     * {
     *   "inputs": { "topic": "...", "question": "..." },
     *   "crew_config": { "agents": [...], "tasks": [...] }
     * }
     * </pre>
     */
    public Map<String, Object> adapt(AgentInteropProtocol.AgentTask task) {
        Map<String, Object> inputs = new HashMap<>();
        inputs.put("goal", task.getGoal());
        inputs.put("taskId", task.getTaskId());
        inputs.put("sourcePlatform", task.getSourcePlatform());
        if (task.getContext() != null) {
            inputs.putAll(task.getContext());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("inputs", inputs);
        payload.put("crew_config", buildCrewConfig(task));
        payload.put("callback_url", task.getCallbackUrl());

        log.debug("[CrewAiAdapter] 转换任务: taskId={} -> CrewAI Kickoff 格式", task.getTaskId());
        return payload;
    }

    /**
     * 解析 CrewAI 返回结果
     */
    public AgentInteropProtocol.AgentTaskResult parse(Map<String, Object> response) {
        if (response == null) {
            return AgentInteropProtocol.AgentTaskResult.builder()
                    .status("FAILED")
                    .error("CrewAI 返回空响应")
                    .build();
        }

        String status = "COMPLETED";
        String output = null;
        String error = null;

        Object resultObj = response.get("result");
        if (resultObj instanceof Map<?, ?> resultMap) {
            output = resultMap.get("output") != null ? resultMap.get("output").toString() : null;
            error = resultMap.get("error") != null ? resultMap.get("error").toString() : null;
        } else if (resultObj != null) {
            output = resultObj.toString();
        }

        if (output == null) {
            output = response.get("output") != null ? response.get("output").toString() : null;
        }
        if (error == null) {
            error = response.get("error") != null ? response.get("error").toString() : null;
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
                        "platform", "crewai",
                        "raw_response", response
                ))
                .build();
    }

    /**
     * 构建 CrewAI 配置（简化版）
     */
    private Map<String, Object> buildCrewConfig(AgentInteropProtocol.AgentTask task) {
        Map<String, Object> agent = new HashMap<>();
        agent.put("role", "Delegated Agent");
        agent.put("goal", task.getGoal());
        agent.put("backstory", "从 AgentCraft 平台接收到的委托任务执行者");
        agent.put("allow_delegation", false);

        Map<String, Object> crewTask = new HashMap<>();
        crewTask.put("description", task.getGoal());
        crewTask.put("expected_output", "详细的结果报告");
        crewTask.put("agent", "delegated_agent");

        Map<String, Object> config = new HashMap<>();
        config.put("agents", List.of(agent));
        config.put("tasks", List.of(crewTask));
        config.put("process", "sequential");
        config.put("verbose", true);

        return config;
    }
}

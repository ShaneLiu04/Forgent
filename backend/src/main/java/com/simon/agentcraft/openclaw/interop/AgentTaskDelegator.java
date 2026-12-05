package com.simon.agentcraft.openclaw.interop;

import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.openclaw.interop.adapter.AutoGenAdapter;
import com.simon.agentcraft.openclaw.interop.adapter.CrewAiAdapter;
import com.simon.agentcraft.openclaw.interop.adapter.DifyAdapter;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;

/**
 * 任务委托核心
 *
 * <p>将 AgentCraft 内部任务委托给外部 Agent 平台（CrewAI / AutoGen / Dify）执行，
 * 支持异步回调和同步轮询两种模式。委托前经过 HarnessEngine 安全检查。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentTaskDelegator {

    private final AgentRegistryService registryService;
    private final HarnessEngine harnessEngine;
    private final CrewAiAdapter crewAiAdapter;
    private final AutoGenAdapter autoGenAdapter;
    private final DifyAdapter difyAdapter;
    private final AgentInteropProperties properties;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.beans.factory.annotation.Qualifier("safeRestTemplate")
    private RestTemplate restTemplate;

    // 委托任务追踪：taskId -> Future
    private final ConcurrentHashMap<String, CompletableFuture<AgentInteropProtocol.AgentTaskResult>> pendingTasks = new ConcurrentHashMap<>();

    // 同步轮询线程池
    private final ExecutorService pollExecutor = new ThreadPoolExecutor(
            2, 8, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(128),
            new ThreadPoolExecutor.CallerRunsPolicy());

    @PreDestroy
    public void shutdown() {
        pollExecutor.shutdownNow();
    }

    /**
     * 将任务委托给外部 Agent 平台
     *
     * @param task 跨平台任务
     * @return 任务结果（同步模式阻塞等待，异步模式返回 PENDING 状态）
     */
    public AgentInteropProtocol.AgentTaskResult delegate(AgentInteropProtocol.AgentTask task) {
        // 1. Harness 安全检查
        String tempCraftId = "interop-" + task.getTaskId();
        HarnessDecision decision = harnessEngine.evaluateInput(
                tempCraftId, task.getUserId(), task.getGoal(), task.getGoal());
        if (decision.getAction() == HarnessAction.BLOCK) {
            log.warn("[AgentTaskDelegator] 任务被 Harness 拦截: taskId={} reason={}",
                    task.getTaskId(), decision.getReason());
            return AgentInteropProtocol.AgentTaskResult.builder()
                    .taskId(task.getTaskId())
                    .status("BLOCKED")
                    .error("Harness 拦截: " + decision.getReason())
                    .build();
        }

        // 2. 确定目标平台
        String platform = task.getTargetPlatform();
        if (platform == null || platform.isBlank()) {
            // 尝试按能力匹配
            Optional<AgentInteropProtocol.AgentRegistration> matched =
                    registryService.matchCapability(task.getTaskType());
            if (matched.isPresent()) {
                platform = matched.get().getPlatform();
                task.setTargetPlatform(platform);
            } else {
                return buildErrorResult(task.getTaskId(), "未找到支持该任务类型的外部 Agent 平台");
            }
        }

        // 3. 获取目标 Agent 端点
        Optional<AgentInteropProtocol.AgentRegistration> targetOpt =
                registryService.discover(platform).stream().findFirst();
        if (targetOpt.isEmpty()) {
            return buildErrorResult(task.getTaskId(), "目标平台未注册: " + platform);
        }
        AgentInteropProtocol.AgentRegistration target = targetOpt.get();

        // 4. 按平台分发
        return switch (platform.toLowerCase(Locale.ROOT)) {
            case "crewai" -> delegateToCrewai(task, target);
            case "autogen" -> delegateToAutogen(task, target);
            case "dify" -> delegateToDify(task, target);
            default -> {
                // 通用 HTTP 委托
                yield delegateGeneric(task, target);
            }
        };
    }

    /**
     * 委托给 CrewAI（通过 HTTP API）
     */
    public AgentInteropProtocol.AgentTaskResult delegateToCrewai(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target) {
        log.info("[AgentTaskDelegator] 委托任务给 CrewAI: taskId={} endpoint={}",
                task.getTaskId(), target.getEndpoint());

        try {
            Map<String, Object> payload = crewAiAdapter.adapt(task);
            return executeRemote(task, target, payload);
        } catch (Exception e) {
            log.error("[AgentTaskDelegator] CrewAI 委托失败: taskId={}", task.getTaskId(), e);
            return buildErrorResult(task.getTaskId(), "CrewAI 委托失败: " + e.getMessage());
        }
    }

    /**
     * 委托给 AutoGen（通过 HTTP API）
     */
    public AgentInteropProtocol.AgentTaskResult delegateToAutogen(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target) {
        log.info("[AgentTaskDelegator] 委托任务给 AutoGen: taskId={} endpoint={}",
                task.getTaskId(), target.getEndpoint());

        try {
            Map<String, Object> payload = autoGenAdapter.adapt(task);
            return executeRemote(task, target, payload);
        } catch (Exception e) {
            log.error("[AgentTaskDelegator] AutoGen 委托失败: taskId={}", task.getTaskId(), e);
            return buildErrorResult(task.getTaskId(), "AutoGen 委托失败: " + e.getMessage());
        }
    }

    /**
     * 委托给 Dify（通过 Dify API）
     */
    public AgentInteropProtocol.AgentTaskResult delegateToDify(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target) {
        log.info("[AgentTaskDelegator] 委托任务给 Dify: taskId={} endpoint={}",
                task.getTaskId(), target.getEndpoint());

        try {
            Map<String, Object> payload = difyAdapter.adapt(task);
            return executeRemote(task, target, payload);
        } catch (Exception e) {
            log.error("[AgentTaskDelegator] Dify 委托失败: taskId={}", task.getTaskId(), e);
            return buildErrorResult(task.getTaskId(), "Dify 委托失败: " + e.getMessage());
        }
    }

    /**
     * 通用 HTTP 远程执行
     */
    private AgentInteropProtocol.AgentTaskResult executeRemote(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target,
            Map<String, Object> payload) {

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (target.getAuthToken() != null && !target.getAuthToken().isBlank()) {
            headers.set("Authorization", "Bearer " + target.getAuthToken());
        }
        headers.set("X-Source-Platform", "agentcraft");
        headers.set("X-Task-Id", task.getTaskId());

        HttpEntity<Map<String, Object>> requestEntity = new HttpEntity<>(payload, headers);

        // 异步回调模式
        if (task.getCallbackUrl() != null && !task.getCallbackUrl().isBlank()) {
            return executeAsync(task, target, requestEntity);
        }

        // 同步轮询模式
        return executeSync(task, target, requestEntity);
    }

    /**
     * 异步执行：立即返回 PENDING，通过回调接收结果
     */
    private AgentInteropProtocol.AgentTaskResult executeAsync(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target,
            HttpEntity<Map<String, Object>> requestEntity) {

        CompletableFuture<AgentInteropProtocol.AgentTaskResult> future = new CompletableFuture<>();
        pendingTasks.put(task.getTaskId(), future);
        future.orTimeout(10, TimeUnit.MINUTES)
                .whenComplete((result, error) -> pendingTasks.remove(task.getTaskId()));

        CompletableFuture.runAsync(() -> {
            try {
                com.simon.agentcraft.security.SafeUrlValidator.validate(target.getEndpoint());
                ResponseEntity<String> response = restTemplate.postForEntity(
                        target.getEndpoint(), requestEntity, String.class);
                log.info("[AgentTaskDelegator] 异步任务已提交: taskId={} status={}",
                        task.getTaskId(), response.getStatusCode());
            } catch (Exception e) {
                log.error("[AgentTaskDelegator] 异步任务提交失败: taskId={}", task.getTaskId(), e);
                future.complete(buildErrorResult(task.getTaskId(), "提交失败"));
            }
        }, pollExecutor);

        return AgentInteropProtocol.AgentTaskResult.builder()
                .taskId(task.getTaskId())
                .status("PENDING")
                .output("任务已提交至 " + target.getPlatform() + "，等待回调")
                .build();
    }

    /**
     * 同步执行：阻塞等待远程返回
     */
    private AgentInteropProtocol.AgentTaskResult executeSync(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target,
            HttpEntity<Map<String, Object>> requestEntity) {

        try {
            com.simon.agentcraft.security.SafeUrlValidator.validate(target.getEndpoint());
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    target.getEndpoint(), requestEntity, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                return AgentInteropProtocol.AgentTaskResult.builder()
                        .taskId(task.getTaskId())
                        .status("COMPLETED")
                        .output(body.get("output") != null ? body.get("output").toString() : null)
                        .metrics(Map.of(
                                "httpStatus", response.getStatusCode().value(),
                                "platform", target.getPlatform()
                        ))
                        .build();
            } else {
                return buildErrorResult(task.getTaskId(),
                        "HTTP " + response.getStatusCode() + " 从 " + target.getPlatform());
            }
        } catch (Exception e) {
            log.error("[AgentTaskDelegator] 同步执行失败: taskId={}", task.getTaskId(), e);
            return buildErrorResult(task.getTaskId(), "同步执行失败，请查看服务端日志");
        }
    }

    /**
     * 通用委托（未知平台）
     */
    private AgentInteropProtocol.AgentTaskResult delegateGeneric(
            AgentInteropProtocol.AgentTask task,
            AgentInteropProtocol.AgentRegistration target) {
        log.info("[AgentTaskDelegator] 通用委托: taskId={} platform={}",
                task.getTaskId(), target.getPlatform());
        return executeRemote(task, target, Map.of(
                "taskId", task.getTaskId(),
                "goal", task.getGoal(),
                "context", task.getContext()
        ));
    }

    /**
     * 获取挂起的任务 Future
     */
    public Optional<CompletableFuture<AgentInteropProtocol.AgentTaskResult>> getPendingTask(String taskId) {
        return Optional.ofNullable(pendingTasks.get(taskId));
    }

    /**
     * 完成挂起的任务
     */
    public void completePendingTask(String taskId, AgentInteropProtocol.AgentTaskResult result) {
        CompletableFuture<AgentInteropProtocol.AgentTaskResult> future = pendingTasks.remove(taskId);
        if (future != null && !future.isDone()) {
            future.complete(result);
        }
    }

    private AgentInteropProtocol.AgentTaskResult buildErrorResult(String taskId, String error) {
        return AgentInteropProtocol.AgentTaskResult.builder()
                .taskId(taskId)
                .status("FAILED")
                .error(error)
                .build();
    }
}

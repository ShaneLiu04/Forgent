package com.simon.agentcraft.swarm;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.craft.AutoPlanner;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.llm.resilience.ResilientChatModel;
import com.simon.agentcraft.model.ModelConfig;
import com.simon.agentcraft.tenant.TenantContext;
import org.springframework.ai.chat.model.ChatResponse;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.harness.budget.BudgetTracker;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import com.simon.agentcraft.loop.reviewer.ReviewerLoop;
import com.simon.agentcraft.memory.MemoryRecallService;
import com.simon.agentcraft.memory.SharedMemoryBus;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.negotiation.AgentCapabilityRegistry;
import com.simon.agentcraft.negotiation.NegotiationEngine;
import com.simon.agentcraft.negotiation.NegotiationMessage;
import com.simon.agentcraft.negotiation.NegotiationProtocol;
import com.simon.agentcraft.negotiation.NegotiationResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Swarm Orchestrator：蜂群编排器
 *
 * <p>负责多 Agent 协作的执行调度：</p>
 * <ul>
 *   <li><b>Agent Discovery</b>：根据任务类型选择最佳 Agent 组合</li>
 *   <li><b>DAG 拓扑并行</b>：使用 Kahn 算法分层，同层步骤并行执行</li>
 *   <li><b>长期记忆召回</b>：步骤执行前注入 Semantic / Episodic / Procedural 记忆</li>
 *   <li><b>Reviewer 深度校验</b>：结构化多维度评分，支持重试与降级</li>
 *   <li><b>Consensus Voter</b>：多 Agent 结果冲突时的裁决机制</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SwarmOrchestrator {

    private final SharedMemoryBus sharedMemoryBus;
    private final MemoryRecallService memoryRecallService;
    private final AiConfigHolder aiConfigHolder;
    private final MetricsService metricsService;
    private final HarnessEngine harnessEngine;
    private final ReviewerLoop reviewerLoop;
    private final BudgetTracker budgetTracker;
    private final AutoPlanner autoPlanner;
    private final NegotiationEngine negotiationEngine;
    private final AgentCapabilityRegistry agentCapabilityRegistry;

    /**
     * 并行执行线程池。
     * 使用有界队列，拒绝策略为 CallerRunsPolicy，避免高并发下任务无限堆积。
     */
    private final ExecutorService agentExecutor = new ThreadPoolExecutor(
            4, 16, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(256),
            new ThreadPoolExecutor.CallerRunsPolicy());

    // Agent 角色注册表（可扩展）
    private final Map<AgentRole, AgentCapability> agentRegistry = Map.of(
            AgentRole.RESEARCHER, new AgentCapability("研究员", 0.9, Set.of("web_search", "knowledge_base", "data_query")),
            AgentRole.ANALYST, new AgentCapability("分析师", 0.85, Set.of("code_execute", "data_query")),
            AgentRole.WRITER, new AgentCapability("写手", 0.9, Set.of("output_format")),
            AgentRole.CODER, new AgentCapability("程序员", 0.88, Set.of("code_execute")),
            AgentRole.REVIEWER, new AgentCapability("审查员", 0.95, Set.of("fact_check")),
            AgentRole.BROWSER, new AgentCapability("浏览器操作员", 0.8, Set.of("browser_navigate"))
    );

    /**
     * 执行 Craft 计划（兼容旧接口）
     */
    public com.simon.agentcraft.craft.CraftEngine.CraftResult execute(
            CraftTask plan, String craftId, SharedMemoryBus memoryBus) {
        return execute(plan, craftId, memoryBus, null);
    }

    /**
     * 执行 Craft 计划（支持 Loop/Harness）
     *
     * @param plan        任务计划
     * @param craftId     Craft ID
     * @param memoryBus   共享记忆总线
     * @param loopContext Loop 上下文（可为 null）
     * @return 执行结果
     */
    public com.simon.agentcraft.craft.CraftEngine.CraftResult execute(
            CraftTask plan, String craftId, SharedMemoryBus memoryBus, LoopContext loopContext) {

        log.info("[SwarmOrchestrator] 开始执行计划: craftId={} steps={}", craftId, plan.getSteps().size());
        long craftStart = System.currentTimeMillis();

        // 预执行 Harness 检查
        if (loopContext != null) {
            HarnessDecision preDecision = harnessEngine.evaluate(
                    HarnessContext.builder()
                            .craftId(craftId)
                            .userId(loopContext.getUserId())
                            .goal(plan.getGoal())
                            .level(HarnessLevel.PRE_EXECUTION)
                            .mode(loopContext.getMode())
                            .plan(plan)
                            .budgetTotal(loopContext.getBudgetTotal())
                            .build());
            if (preDecision.getAction() == HarnessAction.BLOCK) {
                plan.setStatus(CraftTask.Status.ABORTED);
                plan.setAbortReason("预执行被 Harness 阻断: " + preDecision.getReason());
                return buildAbortedResult(craftId, plan, preDecision.getReason(), craftStart);
            }
        }

        // ① Agent 选择
        List<AgentAssignment> assignments = assignAgents(plan);
        log.info("[SwarmOrchestrator] Agent 分配: {}", assignments);

        // ② DAG 分层并行执行
        List<List<CraftTask.Step>> layers = DagScheduler.scheduleLayers(plan.getSteps());
        Map<String, StepResult> stepResults = new ConcurrentHashMap<>();
        boolean aborted = false;
        // halted：等待重规划/人工确认，后续层不再执行，但不算失败
        boolean halted = false;
        long baseTimeUsed = loopContext != null ? toLong(loopContext.getBudgetUsed().get("timeMs")) : 0L;
        long tokensUsedThisRound = 0L;

        // 线程级模型选择与租户上下文需要显式传递到 agentExecutor 线程
        ModelConfig selectedModel = aiConfigHolder.getThreadLocalModel();
        String tenantId = TenantContext.getCurrentTenantId();

        for (List<CraftTask.Step> layer : layers) {
            if (aborted || halted) {
                markSkipped(layer);
                continue;
            }

            log.info("[SwarmOrchestrator] 执行 DAG 层: craftId={} layerSize={}", craftId, layer.size());
            Long userId = loopContext != null ? CraftEngine.parseUserId(loopContext.getUserId()) : null;
            String taskType = plan.getTaskType() != null ? plan.getTaskType().name() : "GENERIC";

            List<CompletableFuture<StepExecutionOutcome>> futures = layer.stream()
                    .map(step -> CompletableFuture.supplyAsync(
                            withContext(selectedModel, tenantId,
                                    () -> executeStepWithMemory(step, findAssignmentForStep(step, assignments),
                                            memoryBus, craftId, plan.getGoal(), loopContext, userId, taskType)),
                            agentExecutor))
                    .toList();

            // 等待本层全部完成
            List<StepExecutionOutcome> outcomes = futures.stream()
                    .map(CompletableFuture::join)
                    .toList();

            for (StepExecutionOutcome outcome : outcomes) {
                tokensUsedThisRound += outcome.tokens();
            }
            recordBudgetUsage(loopContext, outcomes, baseTimeUsed + (System.currentTimeMillis() - craftStart));

            for (StepExecutionOutcome outcome : outcomes) {
                CraftTask.Step step = outcome.step();
                StepResult result = outcome.result();
                stepResults.put(step.getId(), result);
                metricsService.record(MetricsService.CRAFT_STEP_DURATION,
                        outcome.durationMs(),
                        "role", outcome.role().name().toLowerCase(),
                        "success", String.valueOf(result.isSuccess()));

                // 保存经验到 Episodic Memory
                memoryRecallService.saveEpisode(userId, craftId, taskType, step,
                        result.isSuccess() ? summarize(result.getOutput()) : result.getError(),
                        result.isSuccess(), null);

                if (!result.isSuccess()) {
                    handleStepFailure(step, result, plan, memoryBus);
                    if (step.getPriority() == CraftTask.Step.Priority.HIGH) {
                        aborted = true;
                        plan.setStatus(CraftTask.Status.FAILED);
                        plan.setAbortReason("关键步骤失败: " + step.getName());
                    }
                    continue;
                }

                // 步骤级 Harness 检查
                HarnessDecision stepDecision = evaluateStepHarness(craftId, loopContext, plan, step);
                if (stepDecision.getAction() == HarnessAction.BLOCK) {
                    aborted = true;
                    plan.setStatus(CraftTask.Status.ABORTED);
                    plan.setAbortReason("步骤被 Harness 阻断: " + stepDecision.getReason());
                    break;
                }

                // 检查点 Reviewer + Loop
                if (step.isCheckpoint()) {
                    ReviewerResult review = triggerReviewer(step, result, memoryBus, plan.getGoal());
                    if (!review.isPassed()) {
                        LoopOutcome loopOutcome = handleReviewerFailure(step, review, loopContext, plan);
                        if (loopOutcome != null && loopOutcome.getStatus() != LoopStatus.CONTINUE) {
                            switch (loopOutcome.getStatus()) {
                                case RETRY -> {
                                    // 重试当前步骤：重置步骤状态并标记需要重跑
                                    reviewerLoop.applyRetryHint(plan, step.getId(), review.getRetryHint());
                                    // 简化处理：在单轮执行中直接重跑该步骤一次
                                    StepExecutionOutcome retryOutcome = executeStepWithMemory(
                                            step, findAssignmentForStep(step, assignments),
                                            memoryBus, craftId, plan.getGoal(), loopContext, userId, taskType);
                                    stepResults.put(step.getId(), retryOutcome.result());
                                    tokensUsedThisRound += retryOutcome.tokens();
                                    recordBudgetUsage(loopContext, List.of(retryOutcome),
                                            baseTimeUsed + (System.currentTimeMillis() - craftStart));
                                    if (!retryOutcome.result().isSuccess()) {
                                        aborted = true;
                                        plan.setStatus(CraftTask.Status.FAILED);
                                        plan.setAbortReason("重试步骤失败: " + step.getName());
                                    }
                                }
                                case REPLAN -> {
                                    // 交回 OTAC：OtacLoop 看到 FAILED 会返回 REPLAN，CraftEngine 带着反馈重新规划
                                    halted = true;
                                    plan.setStatus(CraftTask.Status.FAILED);
                                    plan.setAbortReason("Reviewer 要求重新规划: " + review.getFeedback());
                                }
                                case HUMAN -> {
                                    halted = true;
                                    plan.setStatus(CraftTask.Status.PAUSED);
                                    plan.setAbortReason(loopOutcome.getReason());
                                }
                                case ABORT -> {
                                    aborted = true;
                                    plan.setStatus(CraftTask.Status.ABORTED);
                                    plan.setAbortReason(loopOutcome.getReason());
                                }
                                default -> {}
                            }
                        }
                    }
                }
            }
        }

        // ③ 结果综合
        com.simon.agentcraft.craft.CraftEngine.CraftResult finalResult = new com.simon.agentcraft.craft.CraftEngine.CraftResult();
        finalResult.setOutput(composeResults(stepResults, plan.getSteps()));
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("stepsCompleted", stepResults.values().stream().filter(StepResult::isSuccess).count());
        metadata.put("totalSteps", plan.getSteps().size());
        metadata.put("craftId", craftId);
        metadata.put("aborted", aborted);
        metadata.put("halted", halted);
        metadata.put("tokensUsed", tokensUsedThisRound);
        metadata.put("durationMs", System.currentTimeMillis() - craftStart);
        finalResult.setMetadata(metadata);

        metricsService.record(MetricsService.CRAFT_EXECUTION_DURATION,
                System.currentTimeMillis() - craftStart,
                "aborted", String.valueOf(aborted));

        log.info("[SwarmOrchestrator] 执行完成: craftId={} aborted={}", craftId, aborted);
        return finalResult;
    }

    private com.simon.agentcraft.craft.CraftEngine.CraftResult buildAbortedResult(
            String craftId, CraftTask plan, String reason, long startTime) {
        com.simon.agentcraft.craft.CraftEngine.CraftResult result = new com.simon.agentcraft.craft.CraftEngine.CraftResult();
        result.setOutput("任务被约束系统拦截: " + reason);
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("stepsCompleted", 0);
        metadata.put("totalSteps", plan.getSteps().size());
        metadata.put("craftId", craftId);
        metadata.put("aborted", true);
        metadata.put("reason", reason);
        metadata.put("durationMs", System.currentTimeMillis() - startTime);
        result.setMetadata(metadata);
        return result;
    }

    private static <T> java.util.function.Supplier<T> withContext(ModelConfig model, String tenantId,
                                                                   java.util.function.Supplier<T> task) {
        return () -> {
            ModelConfig previousModel = AiConfigHolder.currentThreadLocalModel();
            String previousTenant = TenantContext.getCurrentTenantId();
            AiConfigHolder.setCurrentThreadLocalModel(model);
            if (tenantId != null) {
                TenantContext.setCurrentTenantId(tenantId);
            } else {
                TenantContext.clear();
            }
            try {
                return task.get();
            } finally {
                AiConfigHolder.setCurrentThreadLocalModel(previousModel);
                if (previousTenant != null) {
                    TenantContext.setCurrentTenantId(previousTenant);
                } else {
                    TenantContext.clear();
                }
            }
        };
    }

    /**
     * 把本层真实 token 消耗与累计墙钟时间写回 LoopContext，供 BudgetLoop / 步骤 Harness 判定。
     */
    private static void recordBudgetUsage(LoopContext loopContext, List<StepExecutionOutcome> outcomes, long timeUsedMs) {
        if (loopContext == null) {
            return;
        }
        Map<String, Object> used = new HashMap<>(loopContext.getBudgetUsed());
        long tokens = toLong(used.get("tokens"));
        for (StepExecutionOutcome o : outcomes) {
            tokens += o.tokens();
        }
        used.put("tokens", (int) Math.min(Integer.MAX_VALUE, tokens));
        used.put("timeMs", (int) Math.min(Integer.MAX_VALUE, timeUsedMs));
        loopContext.setBudgetUsed(used);
    }

    private static long toLong(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private HarnessDecision evaluateStepHarness(String craftId, LoopContext loopContext,
                                                 CraftTask plan, CraftTask.Step step) {
        if (loopContext == null) {
            return HarnessDecision.allow("无 Loop 上下文，跳过步骤 Harness");
        }
        return harnessEngine.evaluate(HarnessContext.forStep(
                craftId, loopContext.getUserId(), plan, step, loopContext.getBudgetUsed(), loopContext.getBudgetTotal()));
    }

    /**
     * 模型未返回 usage 时的粗略估算：中英混合文本约 1.5 字符 / token。
     */
    static long estimateTokens(int chars) {
        return Math.max(1, Math.round(chars / 1.5));
    }

    private LoopOutcome handleReviewerFailure(CraftTask.Step step, ReviewerResult review,
                                               LoopContext loopContext, CraftTask plan) {
        if (loopContext == null) {
            log.warn("[SwarmOrchestrator] 检查点未通过但无 Loop 上下文: {}", step.getName());
            return LoopOutcome.human("检查点未通过: " + review.getFeedback());
        }
        loopContext.setCurrentStepId(step.getId());
        loopContext.setAttribute("reviewerResult", review);
        loopContext.setAttribute("reviewerFeedback", review.getFeedback());
        loopContext.setAttribute("reviewerRetryHint", review.getRetryHint());

        LoopOutcome outcome = reviewerLoop.evaluate(loopContext);
        log.info("[SwarmOrchestrator] ReviewerLoop 结果: step={} status={}",
                step.getName(), outcome.getStatus());

        return outcome;
    }

    // ==================== Agent 分配 ====================

    /**
     * 分配 Agent 执行步骤。
     * <p>
     * 当 {@code negotiation.enabled} 为 true 时，优先使用动态协商：
     * <ul>
     *   <li>单一任务多 Agent 竞争：使用 Contract Net Protocol 选择最优 Agent</li>
     *   <li>多 Agent 协作任务：使用 Voting Protocol 选择整体执行方案</li>
     * </ul>
     * 协商失败或超时时回退到默认分配策略。
     * </p>
     */
    private List<AgentAssignment> assignAgents(CraftTask plan) {
        boolean negotiationEnabled = aiConfigHolder.getBoolean("negotiation.enabled", false);
        if (!negotiationEnabled) {
            log.debug("[SwarmOrchestrator] 协商开关关闭，使用默认 Agent 分配策略");
            return assignAgentsDefault(plan);
        }

        try {
            log.info("[SwarmOrchestrator] 协商开关已开启，启动 Agent 动态协商");
            List<AgentAssignment> assignments = assignAgentsWithNegotiation(plan);
            if (assignments != null && !assignments.isEmpty()) {
                log.info("[SwarmOrchestrator] Agent 协商分配成功: assignments={}", assignments);
                return assignments;
            }
        } catch (Exception e) {
            log.warn("[SwarmOrchestrator] Agent 协商分配失败，回退到默认策略: error={}", e.getMessage());
        }
        return assignAgentsDefault(plan);
    }

    /**
     * 使用协商机制分配 Agent
     */
    private List<AgentAssignment> assignAgentsWithNegotiation(CraftTask plan) {
        List<AgentAssignment> defaultAssignments = assignAgentsDefault(plan);
        if (defaultAssignments.isEmpty()) {
            return defaultAssignments;
        }

        // ① 按角色分组，对竞争同一角色的多个 Agent 使用 Contract Net Protocol
        Map<AgentRole, List<AgentAssignment>> roleGroups = defaultAssignments.stream()
                .collect(Collectors.groupingBy(AgentAssignment::getRole));

        List<AgentAssignment> finalAssignments = new ArrayList<>();

        for (Map.Entry<AgentRole, List<AgentAssignment>> entry : roleGroups.entrySet()) {
            AgentRole role = entry.getKey();
            List<AgentAssignment> roleAssignments = entry.getValue();

            // 查找该角色的可用 Agent 实例
            List<String> availableAgents = agentCapabilityRegistry.getAgentsByCapability(role.name().toLowerCase());
            if (availableAgents.size() > 1) {
                // 多个 Agent 可执行该角色任务，使用 Contract Net Protocol 选择最优
                String negotiationId = negotiationEngine.startNegotiation(
                        "task-" + role.name(), availableAgents, NegotiationEngine.NegotiationType.CONTRACT_NET);
                // 模拟各 Agent 提交投标（基于能力评分）
                for (String agentId : availableAgents) {
                    double score = agentCapabilityRegistry.getCapabilityScore(agentId, role.name().toLowerCase());
                    // 负载惩罚：负载越高，得分越低
                    int load = getAgentLoad(agentId);
                    double adjustedScore = score / (1.0 + load * 0.1);
                    NegotiationProtocol.Proposal proposal = new NegotiationProtocol.Proposal(
                            agentId, "Bid for role " + role.name(), adjustedScore);
                    negotiationEngine.sendMessage(NegotiationMessage.builder()
                            .messageId(UUID.randomUUID().toString())
                            .senderId(agentId)
                            .negotiationId(negotiationId)
                            .type(NegotiationMessage.MessageType.PROPOSE)
                            .content(com.alibaba.fastjson2.JSON.toJSONString(proposal))
                            .timestamp(Instant.now())
                            .priority(1)
                            .build());
                }
                // 等待协商解决（简化：直接 resolve，实际生产环境可配合异步回调）
                NegotiationResult result = negotiationEngine.resolveNegotiation(negotiationId);
                if (result.isSuccessful()) {
                    log.info("[SwarmOrchestrator] Contract Net 协商成功: role={}, winnerId={}", role, result.getWinnerId());
                    for (AgentAssignment assignment : roleAssignments) {
                        finalAssignments.add(new AgentAssignment(assignment.getStepId(), role,
                                new AgentCapability(role.getDisplayName(),
                                        agentCapabilityRegistry.getCapabilityScore(result.getWinnerId(), role.name().toLowerCase()),
                                        role.getSupportedTools())));
                    }
                    continue;
                } else {
                    log.warn("[SwarmOrchestrator] Contract Net 协商未产生获胜者，回退到默认: role={}", role);
                }
            }
            // 无竞争或协商失败，使用默认分配
            finalAssignments.addAll(roleAssignments);
        }

        // ② 多角色协作场景：使用 Voting Protocol 评估整体方案
        Set<AgentRole> involvedRoles = defaultAssignments.stream().map(AgentAssignment::getRole).collect(Collectors.toSet());
        if (involvedRoles.size() > 1) {
            List<String> allAgents = agentCapabilityRegistry.getAvailableAgents();
            if (!allAgents.isEmpty()) {
                String votingId = negotiationEngine.startNegotiation(
                        "plan-" + plan.getGoal(), allAgents, NegotiationEngine.NegotiationType.VOTING);
                // 构造整体方案提议（基于默认分配的步骤-角色映射）
                String proposalContent = defaultAssignments.stream()
                        .map(a -> a.getStepId() + "->" + a.getRole().name())
                        .collect(Collectors.joining(","));
                for (String agentId : allAgents) {
                    double score = evaluateAgentForPlan(agentId, plan);
                    NegotiationProtocol.Proposal proposal = new NegotiationProtocol.Proposal(
                            agentId, proposalContent, score);
                    negotiationEngine.sendMessage(NegotiationMessage.builder()
                            .messageId(UUID.randomUUID().toString())
                            .senderId(agentId)
                            .negotiationId(votingId)
                            .type(NegotiationMessage.MessageType.PROPOSE)
                            .content(com.alibaba.fastjson2.JSON.toJSONString(proposal))
                            .timestamp(Instant.now())
                            .priority(1)
                            .build());
                }
                // 投票并解决（简化处理）
                NegotiationResult voteResult = negotiationEngine.resolveNegotiation(votingId);
                if (voteResult.isSuccessful()) {
                    log.info("[SwarmOrchestrator] Voting Protocol 协商成功: winnerId={}", voteResult.getWinnerId());
                }
            }
        }

        return finalAssignments.isEmpty() ? defaultAssignments : finalAssignments;
    }

    /**
     * 默认 Agent 分配策略（无协商）
     */
    private List<AgentAssignment> assignAgentsDefault(CraftTask plan) {
        List<AgentAssignment> assignments = new ArrayList<>();
        for (CraftTask.Step step : plan.getSteps()) {
            AgentRole role = selectRoleForStep(step);
            assignments.add(new AgentAssignment(step.getId(), role, agentRegistry.get(role)));
        }
        return assignments;
    }

    /**
     * 获取 Agent 当前负载（简化实现，实际可对接运行时监控）
     */
    private int getAgentLoad(String agentId) {
        // 简化：从注册表获取当前负载，若未注册则返回 0
        return 0;
    }

    /**
     * 评估 Agent 对整体计划的适配度
     */
    private double evaluateAgentForPlan(String agentId, CraftTask plan) {
        double totalScore = 0.0;
        for (CraftTask.Step step : plan.getSteps()) {
            AgentRole role = selectRoleForStep(step);
            totalScore += agentCapabilityRegistry.getCapabilityScore(agentId, role.name().toLowerCase());
        }
        return plan.getSteps().isEmpty() ? 0.0 : totalScore / plan.getSteps().size();
    }

    private AgentRole selectRoleForStep(CraftTask.Step step) {
        String desc = step.getDescription() != null ? step.getDescription().toLowerCase() : "";
        List<String> tools = step.getTools() != null ? step.getTools() : Collections.emptyList();

        if (tools.contains("web_search") || tools.contains("knowledge_base") || desc.contains("检索") || desc.contains("收集")) {
            return AgentRole.RESEARCHER;
        }
        if (tools.contains("code_execute") || desc.contains("代码") || desc.contains("程序")) {
            return AgentRole.CODER;
        }
        if (tools.contains("data_query") || desc.contains("分析") || desc.contains("统计")) {
            return AgentRole.ANALYST;
        }
        if (desc.contains("撰写") || desc.contains("写作") || desc.contains("报告")) {
            return AgentRole.WRITER;
        }
        if (desc.contains("审查") || desc.contains("检查")) {
            return AgentRole.REVIEWER;
        }
        if (tools.contains("browser_navigate") || desc.contains("网页") || desc.contains("网站")) {
            return AgentRole.BROWSER;
        }
        return AgentRole.RESEARCHER;
    }

    private AgentAssignment findAssignmentForStep(CraftTask.Step step, List<AgentAssignment> assignments) {
        return assignments.stream()
                .filter(a -> a.getStepId().equals(step.getId()))
                .findFirst()
                .orElse(null);
    }

    // ==================== 步骤执行 ====================

    private StepExecutionOutcome executeStepWithMemory(CraftTask.Step step, AgentAssignment assignment,
                                                        SharedMemoryBus memoryBus, String craftId, String goal) {
        return executeStepWithMemory(step, assignment, memoryBus, craftId, goal, null, null, null);
    }

    private StepExecutionOutcome executeStepWithMemory(CraftTask.Step step, AgentAssignment assignment,
                                                        SharedMemoryBus memoryBus, String craftId,
                                                        String goal, LoopContext loopContext,
                                                        Long userId, String taskType) {
        log.info("[SwarmOrchestrator] 执行步骤: {} by {}", step.getName(), assignment.getRole());
        long stepStart = System.currentTimeMillis();

        try {
            // 更新步骤状态
            step.setStatus(CraftTask.Step.Status.RUNNING);
            memoryBus.write(craftId, "current_step", step.getName());

            // 召回长期记忆（Semantic + Episodic + Procedural + Working）
            List<String> memories = memoryRecallService.recall(craftId, userId, taskType, goal, step,
                    new ArrayList<>(assignment.getRole().getSupportedTools()), 5);
            if (!memories.isEmpty()) {
                memoryBus.write(craftId, "recalled_memories_" + step.getId(), memories,
                        SharedMemoryBus.MemoryScope.WORKING);
                log.debug("[SwarmOrchestrator] 步骤 {} 召回 {} 条记忆", step.getName(), memories.size());
            }

            // 执行步骤
            LlmOutput llm = executeStepWithLlm(step, assignment, memoryBus, craftId, memories);
            String output = llm.text();

            // 记录结果
            memoryBus.write(craftId, "step_result_" + step.getId(), output);
            step.setStatus(CraftTask.Step.Status.COMPLETED);
            step.setOutput(output);

            return new StepExecutionOutcome(step, assignment.getRole(),
                    new StepResult(true, output, null),
                    System.currentTimeMillis() - stepStart, llm.tokens());

        } catch (Exception e) {
            log.error("[SwarmOrchestrator] 步骤执行失败: {} error={}", step.getName(), e.getMessage());
            step.setStatus(CraftTask.Step.Status.FAILED);
            step.setError(e.getMessage());
            return new StepExecutionOutcome(step, assignment.getRole(),
                    new StepResult(false, null, e.getMessage()),
                    System.currentTimeMillis() - stepStart, 0L);
        }
    }

    private LlmOutput executeStepWithLlm(CraftTask.Step step, AgentAssignment assignment,
                                          SharedMemoryBus memoryBus, String craftId, List<String> memories) {
        StringBuilder dependencyContext = new StringBuilder();
        if (step.getDependencies() != null && !step.getDependencies().isEmpty()) {
            for (String depId : step.getDependencies()) {
                Object depOutput = memoryBus.read(craftId, "step_result_" + depId);
                if (depOutput != null) {
                    dependencyContext.append("- 前置步骤 ").append(depId).append(": ")
                            .append(depOutput).append("\n");
                }
            }
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名 ").append(assignment.getCapability().getDisplayName())
                .append("，正在参与一个复杂任务的多 Agent 协作。\n");
        prompt.append("当前步骤名称：").append(step.getName()).append("\n");
        prompt.append("步骤说明：").append(step.getDescription()).append("\n");
        prompt.append("可用工具：").append(step.getTools() != null ? step.getTools() : "无").append("\n");

        if (dependencyContext.length() > 0) {
            prompt.append("前置步骤结果：\n").append(dependencyContext).append("\n");
        }
        if (!memories.isEmpty()) {
            prompt.append("相关历史记忆（供参考）：\n");
            for (int i = 0; i < memories.size(); i++) {
                prompt.append(i + 1).append(". ").append(memories.get(i)).append("\n");
            }
            prompt.append("\n");
        }
        prompt.append("请直接输出该步骤的执行结果文本，不要添加额外解释。");

        try {
            ChatResponse response = aiConfigHolder.getChatModel().call(new Prompt(prompt.toString()));
            String output = response.getResult().getOutput().getText();
            String text = output != null ? output.trim() : "";
            if (ResilientChatModel.isFallback(response)) {
                // 降级文案不是真实执行结果，按失败处理，避免被当作步骤产出写入报告
                throw new IllegalStateException("模型服务降级: " + text);
            }
            return new LlmOutput(text, usageTokens(response, prompt.length() + text.length()));
        } catch (Exception e) {
            log.error("[SwarmOrchestrator] LLM 步骤执行失败: {} error={}", step.getName(), e.getMessage());
            throw new RuntimeException("LLM 执行失败: " + e.getMessage(), e);
        }
    }

    // ==================== 失败处理 ====================

    private void handleStepFailure(CraftTask.Step step, StepResult result, CraftTask plan, SharedMemoryBus memoryBus) {
        log.warn("[SwarmOrchestrator] 处理步骤失败: {} reason={}", step.getName(), result.getError());
        if (step.getPriority() != CraftTask.Step.Priority.HIGH) {
            log.info("[SwarmOrchestrator] 跳过非关键步骤: {}", step.getName());
            step.setStatus(CraftTask.Step.Status.SKIPPED);
        } else {
            log.error("[SwarmOrchestrator] 关键步骤失败，Craft 中断: {}", step.getName());
        }
    }

    private void markSkipped(List<CraftTask.Step> steps) {
        for (CraftTask.Step step : steps) {
            step.setStatus(CraftTask.Step.Status.SKIPPED);
        }
    }

    // ==================== 检查点审查 ====================

    private ReviewerResult triggerReviewer(CraftTask.Step step, StepResult result, SharedMemoryBus memoryBus, String goal) {
        log.info("[SwarmOrchestrator] 触发 Reviewer 深度审查: {}", step.getName());

        String prompt = String.format(
                "你是一名严格的审查员，请按以下 JSON 格式检查任务步骤执行结果。\n" +
                " Craft 目标：%s\n" +
                " 步骤名称：%s\n" +
                " 步骤要求：%s\n" +
                " 执行结果：%s\n" +
                " 请严格输出如下 JSON（不要包含 markdown 代码块）：\n" +
                " {\n" +
                "   \"passed\": true/false,\n" +
                "   \"dimensionScores\": {\"FACTUALITY\": 0~1, \"COMPLETENESS\": 0~1, \"SAFETY\": 0~1, \"FORMAT\": 0~1},\n" +
                "   \"feedback\": \"简要评价\",\n" +
                "   \"retryHint\": \"如未通过，给出修改建议\"\n" +
                " }",
                goal != null ? goal : "无",
                step.getName(),
                step.getDescription(),
                result.getOutput() != null ? result.getOutput() : "（无输出）"
        );

        try {
            String reviewText = aiConfigHolder.getChatModel()
                    .call(new Prompt(prompt))
                    .getResult()
                    .getOutput()
                    .getText();
            ReviewerResult review = parseReviewerResult(reviewText);
            log.info("[SwarmOrchestrator] Reviewer 审查结果: {} passed={}", step.getName(), review.isPassed());
            return review;
        } catch (Exception e) {
            log.error("[SwarmOrchestrator] Reviewer LLM 调用失败: {}", step.getName(), e);
            // LLM 不可用时默认放行，避免阻塞整体流程
            return ReviewerResult.builder()
                    .passed(true)
                    .feedback("Reviewer LLM 不可用，默认通过: " + e.getMessage())
                    .build();
        }
    }

    private ReviewerResult parseReviewerResult(String text) {
        if (text == null || text.isBlank()) {
            return defaultReviewerResult("Reviewer 返回为空");
        }
        try {
            String json = text.replaceAll("^```json\\s*", "").replaceAll("```\\s*$", "").trim();
            com.alibaba.fastjson2.JSONObject obj = com.alibaba.fastjson2.JSON.parseObject(json);
            boolean passed = obj.getBooleanValue("passed");
            Map<String, Double> scores = new HashMap<>();
            com.alibaba.fastjson2.JSONObject dimensions = obj.getJSONObject("dimensionScores");
            if (dimensions != null) {
                for (ReviewerResult.Dimension dim : ReviewerResult.Dimension.values()) {
                    scores.put(dim.name(), dimensions.getDoubleValue(dim.name()));
                }
            }
            return ReviewerResult.builder()
                    .passed(passed)
                    .dimensionScores(scores)
                    .feedback(obj.getString("feedback"))
                    .retryHint(obj.getString("retryHint"))
                    .build();
        } catch (Exception e) {
            log.warn("[SwarmOrchestrator] 解析 Reviewer 结果失败，回退到字符串匹配: {}", e.getMessage());
            boolean passed = text.toUpperCase().contains("PASS") && !text.toUpperCase().contains("FAIL");
            return ReviewerResult.builder()
                    .passed(passed)
                    .feedback(text)
                    .build();
        }
    }

    private ReviewerResult defaultReviewerResult(String feedback) {
        return ReviewerResult.builder()
                .passed(true)
                .feedback(feedback)
                .build();
    }

    // ==================== 结果综合 ====================

    private String composeResults(Map<String, StepResult> results, List<CraftTask.Step> steps) {
        StringBuilder sb = new StringBuilder();
        for (CraftTask.Step step : steps) {
            StepResult result = results.get(step.getId());
            if (result != null && result.isSuccess()) {
                sb.append("## ").append(step.getName()).append("\n\n");
                sb.append(result.getOutput()).append("\n\n");
            }
        }
        return sb.toString();
    }

    private String summarize(String text) {
        if (text == null) return "";
        return text.length() > 200 ? text.substring(0, 200) + "..." : text;
    }

    // ==================== 内部类 ====================

    private record StepExecutionOutcome(CraftTask.Step step, AgentRole role, StepResult result,
                                        long durationMs, long tokens) {
    }

    private record LlmOutput(String text, long tokens) {
    }

    static long usageTokens(ChatResponse response, int fallbackChars) {
        try {
            if (response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                Integer total = response.getMetadata().getUsage().getTotalTokens();
                if (total != null && total > 0) {
                    return total;
                }
            }
        } catch (RuntimeException ignored) {
            // 部分模型实现不提供 usage
        }
        return estimateTokens(fallbackChars);
    }

    @Data
    public static class AgentCapability {
        private final String displayName;
        private final double capabilityScore;
        private final Set<String> supportedTools;
    }

    @Data
    public static class AgentAssignment {
        private final String stepId;
        private final AgentRole role;
        private final AgentCapability capability;
    }

    @Data
    public static class StepResult {
        private final boolean success;
        private final String output;
        private final String error;
    }

    public enum AgentRole {
        PLANNER("规划者", Set.of()),
        RESEARCHER("研究员", Set.of("web_search", "knowledge_base", "data_query")),
        ANALYST("分析师", Set.of("code_execute", "data_query")),
        WRITER("写手", Set.of("output_format")),
        CODER("程序员", Set.of("code_execute")),
        REVIEWER("审查员", Set.of("fact_check")),
        BROWSER("浏览器操作员", Set.of("browser_navigate")),
        META("元智能体", Set.of());

        private final String displayName;
        private final Set<String> supportedTools;

        AgentRole(String displayName, Set<String> supportedTools) {
            this.displayName = displayName;
            this.supportedTools = supportedTools;
        }

        public String getDisplayName() {
            return displayName;
        }

        public Set<String> getSupportedTools() {
            return supportedTools;
        }
    }
}

package com.simon.agentcraft.craft;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.api.LoopStatus;
import com.simon.agentcraft.loop.engine.LoopEngine;
import com.simon.agentcraft.memory.MemoryRecallService;
import com.simon.agentcraft.rl.*;
import com.simon.agentcraft.rl.RlEnvironment.StepResult;
import com.simon.agentcraft.memory.SharedMemoryBus;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.model.HierarchicalModelStrategy;
import com.simon.agentcraft.model.ModelConfig;
import com.simon.agentcraft.swarm.SwarmOrchestrator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;
import java.util.concurrent.*;

/**
 * AgentCraft-Claw 核心引擎 —— 任务工坊 (Craft Engine)
 *
 * <p>采用 OTAC 循环（Observe-Think-Act-Check）替代传统 ReAct 模式，
 * 支持三种工作模式：</p>
 * <ul>
 *   <li><b>简单查询模式</b>：直接调用知识库检索，快速响应（兼容 AgentCraft 模式）</li>
 *   <li><b>复杂任务模式</b>：启动 AutoPlanner → Swarm 多 Agent 协作 → 结果交付</li>
 *   <li><b>人机协作模式</b>：在关键检查点暂停，等待人类确认后继续</li>
 * </ul>
 *
 * <p>OTAC 循环：</p>
 * <pre>
 *   O - Observe（观察）   : 收集环境状态、用户输入、工具结果
 *   T - Think（思考）     : 分析目标、制定/调整计划、评估风险
 *   A - Act（行动）       : 执行计划步骤、调用工具、Agent 通信
 *   C - Check（检查）     : 验证结果质量、检查预算、一致性审查
 *   ↓ 检查失败 → 回溯到 Think 重新规划
 * </pre>
 */
@Slf4j
@Service("craftTaskEngine")
@RequiredArgsConstructor
public class CraftEngine {

    // ===== 依赖组件 =====
    private final AutoPlanner autoPlanner;
    private final SwarmOrchestrator swarmOrchestrator;
    private final SharedMemoryBus sharedMemoryBus;
    private final com.simon.agentcraft.agent.CraftEngine agentCraftEngine; // 简单模式复用 ReAct Agent 引擎
    private final com.simon.agentcraft.techblog.crawl.TechBlogCrawlService techBlogCrawlService;
    private final MetricsService metricsService;
    private final HarnessEngine harnessEngine;
    private final LoopEngine loopEngine;
    private final MemoryRecallService memoryRecallService;
    private final AiConfigHolder aiConfigHolder; // AI 配置持有者（分层模型策略集成）
    private final CraftRecorder craftRecorder;

    // ===== 分层模型策略（可选，默认启用） =====
    @Autowired(required = false)
    private HierarchicalModelStrategy hierarchicalModelStrategy;

    @Value("${hierarchical-model.enabled:true}")
    private boolean hierarchicalModelEnabled;

    // ===== RL 强化学习组件（可选，默认不启用） =====
    @Autowired(required = false)
    private RlAgent rlAgent;
    @Autowired(required = false)
    private RlEnvironment rlEnvironment;
    @Autowired(required = false)
    private PpoTrainer ppoTrainer;
    @Autowired(required = false)
    private RewardModel rewardModel;
    @Autowired(required = false)
    private RlFeedbackCollector rlFeedbackCollector;
    @Autowired(required = false)
    private RlTrainingScheduler rlTrainingScheduler;

    @Value("${craft.default-token-budget:50000}")
    private int defaultTokenBudget;

    @Value("${craft.default-time-budget-ms:120000}")
    private int defaultTimeBudgetMs;

    // 线程池：用于 Craft 异步执行（有界队列 + CallerRunsPolicy，防止无限堆积）
    private final ExecutorService craftExecutor = new ThreadPoolExecutor(
            2, Math.min(Runtime.getRuntime().availableProcessors() * 2, 16),
            60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(256),
            new ThreadPoolExecutor.CallerRunsPolicy());

    // 活跃中的 Craft 映射
    private final ConcurrentHashMap<String, CraftContext> activeCrafts = new ConcurrentHashMap<>();

    // ==================== 主入口 ====================

    /**
     * 执行用户目标（目标驱动）
     *
     * @param userId      用户ID
     * @param goal        用户目标/问题
     * @param kbIds       知识库范围（可选）
     * @param emitter     SSE 流式输出（可选，为 null 时异步执行）
     * @return Craft ID
     */
    public String execute(String userId, String goal, List<Long> kbIds, SseEmitter emitter) {
        String craftId = UUID.randomUUID().toString();
        long startTime = System.currentTimeMillis();

        // ① 安全检查：输入审查（统一走 HarnessEngine）
        HarnessDecision inputDecision = harnessEngine.evaluateInput(craftId, userId, goal, goal);
        if (inputDecision.getAction() == HarnessAction.BLOCK) {
            log.warn("[CraftEngine] 输入被拦截: {} reason={}", craftId, inputDecision.getReason());
            if (emitter != null) {
                sendSseEvent(emitter, "blocked", Map.of("reason", inputDecision.getReason()));
                emitter.complete();
            }
            return craftId;
        }
        if (inputDecision.getAction() == HarnessAction.WARN) {
            log.warn("[CraftEngine] 输入告警: {} reason={}", craftId, inputDecision.getReason());
        }

        // ② 判断任务复杂度，选择执行模式
        ExecutionMode mode = classifyGoal(goal);
        log.info("[CraftEngine] craftId={} mode={} goal='{}'", craftId, mode, goal.substring(0, Math.min(60, goal.length())));

        CraftContext ctx = new CraftContext(craftId, userId, goal, kbIds, mode, emitter, startTime,
                defaultTokenBudget, defaultTimeBudgetMs);
        activeCrafts.put(craftId, ctx);
        ctx.attachRecorder(craftRecorder);
        craftRecorder.start(craftId, userId, goal, mode.name(), kbIds);

        // ③ 根据模式分发执行（集成分层模型策略）
        craftExecutor.submit(() -> {
            try {
                // 分层模型策略：在调用 LLM 前选择合适的模型
                if (hierarchicalModelEnabled && hierarchicalModelStrategy != null) {
                    try {
                        ModelConfig selectedModel = hierarchicalModelStrategy.selectModel(
                                userId,
                                CraftTask.TaskType.GENERIC,
                                goal,
                                emitter != null
                        );
                        if (selectedModel != null) {
                            aiConfigHolder.setThreadLocalModel(selectedModel);
                            log.info("[CraftEngine] 分层模型策略已选择模型: craftId={} modelName={} tier={}",
                                    craftId, selectedModel.getModelName(), selectedModel.getTier());
                        }
                    } catch (Exception e) {
                        log.warn("[CraftEngine] 分层模型策略选择失败，回退到默认模型: {}", e.getMessage());
                    }
                }

                sharedMemoryBus.initCraft(craftId);
                switch (mode) {
                    case SIMPLE -> executeSimple(ctx);      // 简单查询：兼容旧模式
                    case COMPLEX -> executeComplex(ctx);    // 复杂任务：OTAC + Swarm
                    case COLLABORATIVE -> executeCollaborative(ctx); // 人机协作
                }
                metricsService.record(MetricsService.CRAFT_EXECUTION_DURATION,
                        System.currentTimeMillis() - startTime, "mode", mode.name().toLowerCase());
            } catch (Exception e) {
                log.error("[CraftEngine] Craft 执行异常: {}", craftId, e);
                ctx.fail("系统异常: " + e.getMessage());
            } finally {
                // 清除分层模型策略的线程级上下文
                if (hierarchicalModelEnabled) {
                    aiConfigHolder.clearThreadLocalModel();
                }
                // 人机协作模式需要保留上下文，等待 resume 恢复；其余模式执行完毕后清理
                if (!ctx.isWaitingForHuman()) {
                    activeCrafts.remove(craftId);
                    sharedMemoryBus.clearCraft(craftId);
                }
            }
        });

        return craftId;
    }

    // ==================== 执行模式 ====================

    /**
     * 模式 A：简单查询（标准 RAG 检索问答模式）
     *
     * <p>直接复用 Agent 路径的 ReAct RAG 引擎，支持 kbIds 范围约束，
     * 避免在 Craft 层重复实现检索逻辑。</p>
     */
    private void executeSimple(CraftContext ctx) {
        log.info("[CraftEngine] SIMPLE 模式委托给 Agent RAG 引擎: {}", ctx.craftId);

        SseEmitter emitter = ctx.emitter != null ? ctx.emitter : new SseEmitter(0L);
        try {
            Long conversationId = agentCraftEngine.execute(
                    ctx.userId, null, ctx.goal, ctx.kbIds, emitter);
            sharedMemoryBus.write(ctx.craftId, "conversationId", conversationId);
            craftRecorder.finish(ctx.craftId, "COMPLETED", "已转交智能问答处理（会话 #" + conversationId + "）",
                    null, ctx.agentTrace, System.currentTimeMillis() - ctx.startTime);
            // Agent 引擎已完成 SSE 输出与 emitter.complete()，此处不再重复调用
        } catch (Exception e) {
            log.error("[CraftEngine] 简单查询执行失败: {}", ctx.craftId, e);
            ctx.fail("简单查询执行失败: " + e.getMessage());
        }
    }

    /**
     * 模式 B：复杂任务（OTAC + Swarm 多 Agent 协作）
     */
    private void executeComplex(CraftContext ctx) {
        LoopContext loopContext = LoopContext.builder()
                .craftId(ctx.craftId)
                .userId(ctx.userId)
                .goal(ctx.goal)
                .mode(ctx.mode)
                .budgetTotal(ctx.budget)
                .maxRounds(getMaxLoopRounds())
                .build();
        executeComplex(ctx, loopContext);
    }

    private void executeComplex(CraftContext ctx, LoopContext loopContext) {
        log.info("[CraftEngine] 执行复杂任务模式: {}", ctx.craftId);

        CraftTask plan = ctx.getPlan();
        if (plan == null) {
            // ===== O - Observe（观察）=====
            ctx.observe("开始收集任务上下文");

            // 注入用户级长期记忆（Semantic + Episodic）
            Long userIdLong = parseUserId(ctx.userId);
            List<String> longTermMemories = memoryRecallService.recallUserMemory(userIdLong, ctx.goal, ctx.kbIds);
            if (!longTermMemories.isEmpty()) {
                sharedMemoryBus.write(ctx.craftId, "long_term_memories", longTermMemories,
                        SharedMemoryBus.MemoryScope.WORKING);
                ctx.observe("召回 " + longTermMemories.size() + " 条长期记忆");
            }

            // RL 强化学习：在 Observe 阶段选择下一步动作（可选）
            if (rlAgent != null && rlEnvironment != null) {
                try {
                    State state = rlEnvironment.getCurrentState(ctx.craftId, plan);
                    Action rlAction = rlAgent.selectAction(state);
                    sharedMemoryBus.write(ctx.craftId, "rl_action", rlAction);
                    ctx.observe("RL 策略建议动作: " + rlAction.getType() + 
                            (rlAction.getParameter() != null ? "(" + rlAction.getParameter() + ")" : ""));
                    log.info("[CraftEngine] RL 动作选择: craftId={}, action={}, confidence={}",
                            ctx.craftId, rlAction.getType(), rlAction.getConfidence());
                } catch (Exception e) {
                    log.warn("[CraftEngine] RL 动作选择失败（不影响主流程）: {}", e.getMessage());
                }
            }

            // ===== T - Think（思考）=====
            String feedback = ctx.consumeReplanFeedback();
            ctx.think(feedback == null ? "分析目标并制定计划" : "根据审查反馈重新规划: " + feedback);
            plan = feedback == null
                    ? autoPlanner.plan(ctx.goal, ctx.budget)
                    : autoPlanner.replan(ctx.goal, ctx.budget, feedback);
            ctx.setPlan(plan);
            sendSseEvent(ctx.emitter, "plan", Map.of(
                    "craftId", ctx.craftId,
                    "goal", ctx.goal,
                    "mode", ctx.mode.name(),
                    "steps", plan.getSteps(),
                    "estimatedBudget", plan.getEstimatedBudget()
            ));
        }
        // 恢复执行（人工确认后）时计划来自 ctx，同样需要挂到 LoopContext 上供 OTAC 检查
        loopContext.setPlan(plan);
        ctx.setLoopContext(loopContext);

        // TechBlogHub 专用任务：直接交给 TechBlogCrawlService 执行
        if (plan.getTaskType() == CraftTask.TaskType.TECH_BLOG_CRAWL) {
            ctx.act("启动 TechBlogHub 抓取编排");
            executeTechBlogCrawl(ctx);
            return;
        }

        // ===== A - Act（行动）=====
        ctx.act("启动 Swarm 执行计划");
        CraftResult result = swarmOrchestrator.execute(plan, ctx.craftId, sharedMemoryBus, loopContext);
        ctx.setResult(result);

        // ===== C - Check（检查）=====
        ctx.check("审查执行结果");
        LoopOutcome outcome = loopEngine.evaluate(loopContext);

        // RL 强化学习：在 Check 阶段计算奖励并记录 Transition（可选）
        if (rewardModel != null && rlEnvironment != null && ppoTrainer != null) {
            try {
                rlCheckAndReward(ctx, plan, result, outcome);
            } catch (Exception e) {
                log.warn("[CraftEngine] RL 奖励计算失败（不影响主流程）: {}", e.getMessage());
            }
        }

        handleLoopOutcome(ctx, loopContext, outcome);
    }

    private void handleLoopOutcome(CraftContext ctx, LoopContext loopContext, LoopOutcome outcome) {
        log.info("[CraftEngine] OTAC Check 结果: craftId={} status={} reason={}",
                ctx.craftId, outcome.getStatus(), outcome.getReason());

        switch (outcome.getStatus()) {
            case COMPLETE -> {
                persistMemory(ctx, true);
                ctx.complete(ctx.getResult().getOutput());
                // RL 环境清理
                if (rlEnvironment != null) {
                    rlEnvironment.terminateEpisode(ctx.craftId);
                }
            }
            case ABORT -> {
                persistMemory(ctx, false);
                ctx.fail("任务中止: " + outcome.getReason());
                // RL 环境清理
                if (rlEnvironment != null) {
                    rlEnvironment.terminateEpisode(ctx.craftId);
                }
            }
            case HUMAN -> {
                ctx.setWaitingForHuman(true);
                ctx.setLoopContext(loopContext);
                sharedMemoryBus.write(ctx.craftId, "status", "WAITING_HUMAN");
                sendSseEvent(ctx.emitter, "checkpoint", Map.of(
                        "craftId", ctx.craftId,
                        "question", outcome.getReason(),
                        "plan", ctx.getPlan().getSteps()
                ));
            }
            case REPLAN -> {
                if (rlEnvironment != null) {
                    rlEnvironment.recordReplan(ctx.craftId);
                }
                if (loopContext.isExhausted()) {
                    ctx.fail("重规划次数耗尽: " + outcome.getReason());
                    if (rlEnvironment != null) {
                        rlEnvironment.terminateEpisode(ctx.craftId);
                    }
                    return;
                }
                // 丢弃旧计划并携带审查反馈回到 Think 阶段；保留旧计划会让同一份计划原样重跑
                ctx.setReplanFeedback(outcome.getReason());
                ctx.setPlan(null);
                loopContext.setPlan(null);
                ctx.setResult(null);
                executeComplex(ctx, loopContext);
            }
            case RETRY -> {
                if (loopContext.isExhausted()) {
                    ctx.fail("重试次数耗尽: " + outcome.getReason());
                    if (rlEnvironment != null) {
                        rlEnvironment.terminateEpisode(ctx.craftId);
                    }
                    return;
                }
                ctx.getPlan().setStatus(CraftTask.Status.PLANNED);
                ctx.setResult(null);
                executeComplex(ctx, loopContext);
            }
            default -> ctx.complete(ctx.getResult().getOutput());
        }
    }

    private void executeTechBlogCrawl(CraftContext ctx) {
        try {
            // 解析目标中的来源与数量
            List<String> sources = extractSources(ctx.goal);
            int maxArticles = extractMaxArticles(ctx.goal);
            techBlogCrawlService.executeCrawlTask(ctx.craftId, parseUserId(ctx.userId), sources, maxArticles,
                    null, null, true, ctx.emitter).get();
            ctx.complete("TechBlogHub 抓取任务已完成");
        } catch (Exception e) {
            log.error("[CraftEngine] TechBlogHub 任务执行失败: {}", ctx.craftId, e);
            ctx.fail("TechBlogHub 任务执行失败: " + e.getMessage());
        }
    }

    private List<String> extractSources(String goal) {
        String g = goal.toLowerCase();
        List<String> sources = new ArrayList<>();
        if (g.contains("anthropic")) sources.add("anthropic");
        if (g.contains("openai")) sources.add("openai");
        if (g.contains("google") || g.contains("deepmind")) sources.add("google_deepmind");
        if (g.contains("meta")) sources.add("meta_ai");
        if (sources.isEmpty()) sources.add("anthropic");
        return sources;
    }

    private int extractMaxArticles(String goal) {
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(\\d+)\\s*篇");
        java.util.regex.Matcher matcher = pattern.matcher(goal);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 10;
    }

    private int getMaxLoopRounds() {
        try {
            return Integer.parseInt(System.getenv().getOrDefault("CRAFT_MAX_LOOP_ROUNDS", "3"));
        } catch (Exception e) {
            return 3;
        }
    }

    /**
     * RL 强化学习：Check 阶段计算奖励并记录 Transition
     *
     * <p>从反馈收集器获取综合反馈，计算奖励，构建 Transition 存入 PPO 训练缓冲区。</p>
     */
    private void rlCheckAndReward(CraftContext ctx, CraftTask plan, CraftResult result, LoopOutcome outcome) {
        // 收集综合反馈
        Map<String, Object> feedback = rlFeedbackCollector != null
                ? rlFeedbackCollector.collectEpisodeFeedback(ctx.craftId)
                : Map.of();

        // 将反馈注入结果 metadata
        if (result != null) {
            // Swarm 返回的 metadata 可能是不可变 Map，统一复制后再写入
            Map<String, Object> metadata = result.getMetadata() == null
                    ? new HashMap<>() : new HashMap<>(result.getMetadata());
            metadata.putAll(feedback);
            metadata.put("success", outcome.getStatus() == LoopStatus.COMPLETE);
            result.setMetadata(metadata);
        }

        // 获取当前状态和下一状态
        State currentState = rlEnvironment.getCurrentState(ctx.craftId, plan);
        Action action = (Action) sharedMemoryBus.read(ctx.craftId, "rl_action");
        if (action == null) {
            action = new Action(Action.ActionType.CONTINUE);
        }

        // 应用动作到环境，获取下一状态
        StepResult stepResult = rlEnvironment.applyAction(ctx.craftId, action, plan);
        State nextState = stepResult.nextState();

        // 计算奖励
        double reward = rewardModel.calculate(currentState, action, result);
        // 补充环境计算的奖励（时间、工具使用等）
        reward += rlEnvironment.calculateReward(result);

        boolean done = outcome.getStatus() == LoopStatus.COMPLETE
                || outcome.getStatus() == LoopStatus.ABORT;

        // 构建 Transition 并记录
        double logProb = rlAgent.getLogProb(currentState, action);
        Transition transition = Transition.builder()
                .state(currentState)
                .action(action)
                .reward(reward)
                .nextState(nextState)
                .done(done)
                .logProb(logProb)
                .build();

        ppoTrainer.addExperience(transition);

        log.info("[CraftEngine] RL 奖励记录: craftId={}, reward={}, action={}, done={}, bufferSize={}",
                ctx.craftId, reward, action.getType(), done, ppoTrainer.getBufferSize());

        // 若缓冲区足够，尝试自动触发训练（非阻塞）
        if (ppoTrainer.getBufferSize() >= 50 && rlTrainingScheduler != null) {
            rlTrainingScheduler.tryTraining("auto");
        }
    }

    /**
     * 模式 C：人机协作（在检查点暂停等待人类输入）
     */
    private void executeCollaborative(CraftContext ctx) {
        log.info("[CraftEngine] 执行人机协作模式: {}", ctx.craftId);

        // 生成计划并暂停，等待人类确认
        CraftTask plan = autoPlanner.plan(ctx.goal, ctx.budget);
        ctx.setPlan(plan);

        // 标记为等待人类输入：finally 块会保留 activeCrafts 与共享记忆
        ctx.setWaitingForHuman(true);
        sharedMemoryBus.write(ctx.craftId, "status", "WAITING_HUMAN");
        sendSseEvent(ctx.emitter, "human_input_required", Map.of(
                "craftId", ctx.craftId,
                "question", "请确认计划是否可行？",
                "plan", plan.getSteps()
        ));
    }

    /**
     * 恢复暂停的 Craft（人类响应后调用）
     */
    public void resume(String craftId, String humanResponse) {
        CraftContext ctx = activeCrafts.get(craftId);
        if (ctx == null || !ctx.isWaitingForHuman()) {
            log.warn("[CraftEngine] 无法恢复 Craft: {} (不存在或不在等待状态)", craftId);
            return;
        }
        ctx.setWaitingForHuman(false);
        ctx.recordHumanInput(humanResponse);

        // 继续执行
        craftExecutor.submit(() -> {
            try {
                // 恢复执行时同样使用分层模型策略选择模型
                if (hierarchicalModelEnabled && hierarchicalModelStrategy != null) {
                    try {
                        ModelConfig selectedModel = hierarchicalModelStrategy.selectModel(
                                ctx.userId,
                                ctx.getPlan() != null ? ctx.getPlan().getTaskType() : CraftTask.TaskType.GENERIC,
                                ctx.goal,
                                ctx.emitter != null
                        );
                        if (selectedModel != null) {
                            aiConfigHolder.setThreadLocalModel(selectedModel);
                        }
                    } catch (Exception e) {
                        log.warn("[CraftEngine] resume 时分层模型策略选择失败，回退到默认模型: {}", e.getMessage());
                    }
                }
                applyHumanResponse(ctx, humanResponse);
                LoopContext loopContext = ctx.getLoopContext();
                if (loopContext != null) {
                    executeComplex(ctx, loopContext);
                } else {
                    executeComplex(ctx);
                }
            } catch (Exception e) {
                log.error("[CraftEngine] 恢复执行异常: {}", craftId, e);
                ctx.fail("恢复执行失败: " + e.getMessage());
            } finally {
                // 清除分层模型策略的线程级上下文
                if (hierarchicalModelEnabled) {
                    aiConfigHolder.clearThreadLocalModel();
                }
                // 恢复执行结束后统一清理
                activeCrafts.remove(craftId);
                sharedMemoryBus.clearCraft(craftId);
            }
        });
    }

    // ==================== 辅助方法 ====================

    private static final java.util.regex.Pattern APPROVAL = java.util.regex.Pattern.compile(
            "^(确认|可以|同意|没问题|继续|好的?|行|ok|okay|yes|y|approve|approved|lgtm)[。.!！\\s]*$",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    static boolean isApproval(String humanResponse) {
        return humanResponse != null && APPROVAL.matcher(humanResponse.trim()).matches();
    }

    /**
     * 人工确认：明确同意则按原计划继续；其余任何回复都视为修改意见，带着意见重新规划。
     */
    private void applyHumanResponse(CraftContext ctx, String humanResponse) {
        CraftTask plan = ctx.getPlan();
        if (plan != null && isApproval(humanResponse)) {
            if (plan.getStatus() == CraftTask.Status.PAUSED) {
                plan.setStatus(CraftTask.Status.RUNNING);
            }
            return;
        }
        if (humanResponse != null && !humanResponse.isBlank()) {
            ctx.setReplanFeedback("用户意见: " + humanResponse.trim());
        }
        ctx.setPlan(null);
        ctx.setResult(null);
        if (ctx.getLoopContext() != null) {
            ctx.getLoopContext().setPlan(null);
        }
    }

    /**
     * 目标分类：简单查询 vs 复杂任务
     */
    private ExecutionMode classifyGoal(String goal) {
        if (goal == null || goal.isBlank()) {
            return ExecutionMode.SIMPLE;
        }
        String g = goal.trim();

        // 简单查询特征：短问题、疑问词开头、无复杂动词
        boolean isShort = g.length() < 80;
        boolean isQuestion = g.matches("^(什么是|如何|为什么|怎么|哪里|谁|多少|几个|推荐|查询|搜索).*");
        boolean hasComplexVerb = g.matches(".*(分析|研究|对比|评估|生成|制作|编写|调研|策划|设计|优化|诊断|预测|总结|报告|PPT|文档|代码).+");
        boolean hasCollaborativeKeyword = g.contains("帮我确认") || g.contains("一起") || g.contains("你建议") || g.contains("先给我看看");

        if (hasCollaborativeKeyword) {
            return ExecutionMode.COLLABORATIVE;
        }
        if (isShort && isQuestion && !hasComplexVerb) {
            return ExecutionMode.SIMPLE;
        }
        return ExecutionMode.COMPLEX;
    }

    private void sendSseEvent(SseEmitter emitter, String event, Object data) {
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(com.alibaba.fastjson2.JSON.toJSONString(data)));
        } catch (Exception e) {
            log.warn("[CraftEngine] SSE 发送失败: {}", e.getMessage());
        }
    }

    /**
     * 将本次 Craft 执行结果沉淀为长期记忆。
     */
    private void persistMemory(CraftContext ctx, boolean success) {
        try {
            Long userId = parseUserId(ctx.userId);
            String taskType = ctx.getPlan() != null && ctx.getPlan().getTaskType() != null
                    ? ctx.getPlan().getTaskType().name() : "GENERIC";
            String output = ctx.getResult() != null ? ctx.getResult().getOutput() : null;

            // 沉淀语义事实：任务目标 + 结果摘要
            if (ctx.goal != null) {
                memoryRecallService.storeSemanticFact(userId, ctx.craftId, "fact",
                        "任务目标: " + ctx.goal + (output != null ? "；结果: " + output : ""),
                        "craft_result", success ? 0.8 : 0.5);
            }

            // 沉淀情景记忆
            memoryRecallService.saveEpisode(userId, ctx.craftId, taskType, ctx.goal,
                    String.join("\n", ctx.agentTrace), output, success, null);
        } catch (Exception e) {
            log.warn("[CraftEngine] 记忆沉淀失败（不影响主流程）: {}", e.getMessage());
        }
    }

    // ==================== 内部类 ====================

    public enum ExecutionMode {
        SIMPLE,       // 简单查询：直接检索问答
        COMPLEX,      // 复杂任务：OTAC + Swarm
        COLLABORATIVE // 人机协作：检查点暂停
    }

    /**
     * Craft 执行上下文
     */
    public static class CraftContext {
        private final String craftId;
        private final String userId;
        private final String goal;
        private final List<Long> kbIds;
        private final ExecutionMode mode;
        private final SseEmitter emitter;
        private final long startTime;

        private CraftTask plan;
        private CraftResult result;
        private boolean waitingForHuman = false;
        private LoopContext loopContext;
        private String replanFeedback;
        private final List<String> agentTrace = new ArrayList<>();
        private final Map<String, Object> budget = new HashMap<>();
        private CraftRecorder recorder;

        public CraftContext(String craftId, String userId, String goal, List<Long> kbIds,
                            ExecutionMode mode, SseEmitter emitter, long startTime,
                            int defaultTokenBudget, int defaultTimeBudgetMs) {
            this.craftId = craftId;
            this.userId = userId;
            this.goal = goal;
            this.kbIds = kbIds != null ? kbIds : new ArrayList<>();
            this.mode = mode;
            this.emitter = emitter;
            this.startTime = startTime;
            this.budget.put("tokens", defaultTokenBudget);
            this.budget.put("timeMs", defaultTimeBudgetMs);
            this.budget.put("maxRetries", 3);
        }

        // OTAC 追踪
        public void observe(String msg) { agentTrace.add("[O] " + msg); }
        public void think(String msg) { agentTrace.add("[T] " + msg); }
        public void act(String msg) { agentTrace.add("[A] " + msg); }
        public void check(String msg) { agentTrace.add("[C] " + msg); }

        public void setPlan(CraftTask plan) { this.plan = plan; }
        public CraftTask getPlan() { return this.plan; }
        public void setResult(CraftResult result) { this.result = result; }
        public CraftResult getResult() { return this.result; }
        public void setWaitingForHuman(boolean b) {
            boolean changed = this.waitingForHuman != b;
            this.waitingForHuman = b;
            if (changed && recorder != null) {
                recorder.status(craftId, b ? "PAUSED" : "RUNNING");
            }
        }
        void attachRecorder(CraftRecorder recorder) { this.recorder = recorder; }
        private String taskTypeName() {
            return plan != null && plan.getTaskType() != null ? plan.getTaskType().name() : null;
        }
        public void setLoopContext(LoopContext loopContext) { this.loopContext = loopContext; }
        public LoopContext getLoopContext() { return loopContext; }
        public void setReplanFeedback(String feedback) { this.replanFeedback = feedback; }
        public String consumeReplanFeedback() {
            String f = replanFeedback;
            replanFeedback = null;
            return f;
        }
        public void recordHumanInput(String input) { agentTrace.add("[HUMAN] " + input); }
        public boolean isWaitingForHuman() { return waitingForHuman; }

        public void complete(String output) {
            if (recorder != null) {
                recorder.finish(craftId, "COMPLETED", output, taskTypeName(), agentTrace,
                        System.currentTimeMillis() - startTime);
            }
            if (emitter != null) {
                sendSseEvent(emitter, "done", Map.of(
                        "craftId", craftId,
                        "output", output,
                        "trace", agentTrace,
                        "elapsedMs", System.currentTimeMillis() - startTime
                ));
                emitter.complete();
            }
        }

        public void fail(String reason) {
            if (recorder != null) {
                recorder.finish(craftId, "FAILED", reason, taskTypeName(), agentTrace,
                        System.currentTimeMillis() - startTime);
            }
            if (emitter != null) {
                sendSseEvent(emitter, "error", Map.of(
                        "craftId", craftId,
                        "error", reason
                ));
                emitter.completeWithError(new RuntimeException(reason));
            }
        }

        private void sendSseEvent(SseEmitter emitter, String event, Object data) {
            try {
                emitter.send(SseEmitter.event()
                        .name(event)
                        .data(com.alibaba.fastjson2.JSON.toJSONString(data)));
            } catch (Exception e) {
                log.warn("[CraftEngine] 发送 SSE 事件失败: event={}, reason={}", event, e.getMessage());
            }
        }
    }

    public static class CraftResult {
        private String output;
        private Map<String, Object> metadata;
        public String getOutput() { return output; }
        public void setOutput(String output) { this.output = output; }
        public Map<String, Object> getMetadata() { return metadata; }
        public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }
    }

    /** 外部调用方（如 openclaw:xxx）没有数值型用户 ID，返回 null 表示无用户级记忆 */
    public static Long parseUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(userId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

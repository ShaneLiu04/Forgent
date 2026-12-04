package com.simon.agentcraft.craft;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.rl.Action;
import com.simon.agentcraft.rl.RlAgent;
import com.simon.agentcraft.rl.State;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Auto-Planner：自动规划器
 *
 * <p>将用户目标转化为可执行的 TaskPlan DAG（有向无环图）。
 * 支持动态调整：当执行偏差时，可 REVISE/EXPAND/COMPRESS/ABORT/CONTINUE。</p>
 * <p>支持 RL 策略影响计划生成（如选择工具时参考 RL 建议）。</p>
 *
 * <p>规划原则：</p>
 * <ul>
 *   <li>预估总和 ≤ 预算的 80%</li>
 *   <li>每个步骤有明确的验收标准</li>
 *   <li>关键路径设置检查点</li>
 *   <li>有降级策略（如果某步骤失败怎么办）</li>
 * </ul>
 */
@Slf4j
@Component
public class AutoPlanner {

    private final ChatModel chatModel;

    @Autowired(required = false)
    private RlAgent rlAgent;

    @Value("${craft.planner.default-token-budget:50000}")
    private int defaultTokenBudget;

    @Value("${craft.planner.default-time-budget-ms:120000}")
    private int defaultTimeBudgetMs;

    @Value("${craft.planner.llm-enabled:true}")
    private boolean llmPlanningEnabled = true;

    public AutoPlanner(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    /**
     * 为目标制定执行计划
     *
     * @param goal   用户目标
     * @param budget 预算限制（Token、时间、API 调用次数）
     * @return 任务计划 DAG
     */
    public CraftTask plan(String goal, Map<String, Object> budget) {
        return plan(goal, budget, null);
    }

    /**
     * 根据上一轮审查反馈重新规划（OTAC REPLAN 分支调用）。
     */
    public CraftTask replan(String goal, Map<String, Object> budget, String feedback) {
        return plan(goal, budget, feedback);
    }

    private CraftTask plan(String goal, Map<String, Object> budget, String feedback) {
        log.info("[AutoPlanner] 开始规划: goal='{}' replan={}",
                goal.substring(0, Math.min(60, goal.length())), feedback != null);

        // ① 目标解析：提取任务类型、输出格式、约束条件
        CraftTask.TaskType taskType = classifyTaskType(goal);

        // ② LLM 结构化规划（校验失败时回退模板）；TechBlog 抓取有专用执行器，固定走模板
        List<CraftTask.Step> steps = null;
        String planSource = "template";
        if (llmPlanningEnabled && chatModel != null && taskType != CraftTask.TaskType.TECH_BLOG_CRAWL) {
            steps = tryLlmPlan(goal, taskType, feedback).orElse(null);
            if (steps != null) {
                planSource = "llm";
            }
        }
        if (steps == null) {
            steps = switch (taskType) {
                case RESEARCH_REPORT -> planResearchReport(goal);
                case COMPARATIVE_ANALYSIS -> planComparativeAnalysis(goal);
                case CODE_GENERATION -> planCodeGeneration(goal);
                case DATA_ANALYSIS -> planDataAnalysis(goal);
                case DOCUMENT_CREATION -> planDocumentCreation(goal);
                case TECH_BLOG_CRAWL -> planTechBlogCrawl(goal);
                default -> planGeneric(goal);
            };
            if (feedback != null && !feedback.isBlank()) {
                for (CraftTask.Step s : steps) {
                    s.setDescription(s.getDescription() + "\n【上轮审查反馈】" + feedback);
                }
            }
            // ④ 模板依赖：同一 order 的步骤属于同一阶段，可并行
            buildDependencies(steps);
        }

        // ③ 预算分配
        distributeBudget(steps, budget != null ? budget : Map.of());

        CraftTask plan = new CraftTask();
        plan.setGoal(goal);
        plan.setTaskType(taskType);
        plan.setSteps(steps);
        plan.setEstimatedBudget(calculateEstimatedBudget(steps));
        plan.setStatus(CraftTask.Status.PLANNED);

        // ⑤ RL 策略影响：根据 RL 建议调整工具选择（可选）
        if (rlAgent != null) {
            try {
                applyRlSuggestion(plan);
            } catch (Exception e) {
                log.warn("[AutoPlanner] RL 策略调整失败（不影响主流程）: {}", e.getMessage());
            }
        }

        plan.getEstimatedBudget().put("planSource", planSource);
        log.info("[AutoPlanner] 规划完成: {} steps, type={}, source={}", steps.size(), taskType, planSource);
        return plan;
    }

    // ==================== LLM 结构化规划 ====================

    /** 规划器允许 LLM 使用的工具名，超出部分直接丢弃 */
    static final Set<String> ALLOWED_TOOLS = Set.of(
            "web_search", "knowledge_base", "data_query", "code_execute", "canva");

    static final int MIN_LLM_STEPS = 2;
    static final int MAX_LLM_STEPS = 12;

    private Optional<List<CraftTask.Step>> tryLlmPlan(String goal, CraftTask.TaskType taskType, String feedback) {
        try {
            String prompt = buildPlanningPrompt(goal, taskType, feedback);
            String content = chatModel.call(prompt);
            Optional<List<CraftTask.Step>> parsed = parseLlmPlan(content);
            if (parsed.isEmpty()) {
                log.warn("[AutoPlanner] LLM 计划未通过校验，回退模板");
            }
            return parsed;
        } catch (Exception e) {
            log.warn("[AutoPlanner] LLM 规划失败，回退模板: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private String buildPlanningPrompt(String goal, CraftTask.TaskType taskType, String feedback) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是任务规划器。把用户目标拆成可执行步骤，组成有向无环图（DAG），互不依赖的步骤应当并行。\n")
                .append("只输出 JSON，不要任何解释，格式：\n")
                .append("{\"steps\":[{\"id\":\"s1\",\"name\":\"步骤名\",\"description\":\"验收标准\",")
                .append("\"tools\":[\"web_search\"],\"dependsOn\":[],\"checkpoint\":false,\"priority\":\"HIGH|MEDIUM|LOW\"}]}\n")
                .append("约束：步骤数 ").append(MIN_LLM_STEPS).append("-").append(MAX_LLM_STEPS)
                .append("；tools 只能取自 ").append(new TreeSet<>(ALLOWED_TOOLS))
                .append("；最后一步负责交付；关键质量审查步骤 checkpoint=true。\n")
                .append("任务类型：").append(taskType).append("\n")
                .append("用户目标：").append(goal).append("\n");
        if (feedback != null && !feedback.isBlank()) {
            sb.append("上一轮计划未通过审查，反馈如下，新计划必须针对性改进：").append(feedback).append("\n");
        }
        return sb.toString();
    }

    /**
     * 解析并校验 LLM 返回的计划：步骤数、ID 唯一、依赖存在、无环、工具白名单。
     * 校验通过后重新分配 UUID，并按拓扑层设置 order。
     */
    static Optional<List<CraftTask.Step>> parseLlmPlan(String content) {
        if (content == null) {
            return Optional.empty();
        }
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return Optional.empty();
        }
        com.alibaba.fastjson2.JSONObject root;
        try {
            root = com.alibaba.fastjson2.JSON.parseObject(content.substring(start, end + 1));
        } catch (Exception e) {
            return Optional.empty();
        }
        com.alibaba.fastjson2.JSONArray arr = root == null ? null : root.getJSONArray("steps");
        if (arr == null || arr.size() < MIN_LLM_STEPS || arr.size() > MAX_LLM_STEPS) {
            return Optional.empty();
        }

        Map<String, CraftTask.Step> byLlmId = new LinkedHashMap<>();
        Map<String, List<String>> llmDeps = new HashMap<>();
        for (int i = 0; i < arr.size(); i++) {
            com.alibaba.fastjson2.JSONObject o = arr.getJSONObject(i);
            if (o == null) {
                return Optional.empty();
            }
            String id = o.getString("id");
            String name = o.getString("name");
            if (id == null || id.isBlank() || name == null || name.isBlank() || byLlmId.containsKey(id)) {
                return Optional.empty();
            }
            StepBuilder b = new StepBuilder(truncate(name, 40),
                    truncate(Objects.toString(o.getString("description"), ""), 500), 0);
            com.alibaba.fastjson2.JSONArray tools = o.getJSONArray("tools");
            if (tools != null) {
                for (Object t : tools) {
                    if (t != null && ALLOWED_TOOLS.contains(t.toString())) {
                        b.addTool(t.toString());
                    }
                }
            }
            b.addCheckpoint(Boolean.TRUE.equals(o.getBoolean("checkpoint")));
            String priority = o.getString("priority");
            if (priority != null) {
                try {
                    b.setPriority(CraftTask.Step.Priority.valueOf(priority.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    // 保持默认 MEDIUM
                }
            }
            byLlmId.put(id, b.build());
            List<String> deps = new ArrayList<>();
            com.alibaba.fastjson2.JSONArray d = o.getJSONArray("dependsOn");
            if (d != null) {
                for (Object dep : d) {
                    if (dep != null) {
                        deps.add(dep.toString());
                    }
                }
            }
            llmDeps.put(id, deps);
        }

        // 依赖存在性 + Kahn 拓扑分层（检测环）
        Map<String, Integer> inDegree = new HashMap<>();
        for (String id : byLlmId.keySet()) {
            inDegree.put(id, 0);
        }
        for (Map.Entry<String, List<String>> e : llmDeps.entrySet()) {
            for (String dep : e.getValue()) {
                if (!byLlmId.containsKey(dep) || dep.equals(e.getKey())) {
                    return Optional.empty();
                }
                inDegree.merge(e.getKey(), 1, Integer::sum);
            }
        }
        List<String> frontier = new ArrayList<>();
        inDegree.forEach((id, deg) -> {
            if (deg == 0) {
                frontier.add(id);
            }
        });
        int layer = 1;
        int visited = 0;
        while (!frontier.isEmpty()) {
            List<String> next = new ArrayList<>();
            for (String id : frontier) {
                byLlmId.get(id).setOrder(layer);
                visited++;
                for (Map.Entry<String, List<String>> e : llmDeps.entrySet()) {
                    if (e.getValue().contains(id) && inDegree.merge(e.getKey(), -1, Integer::sum) == 0) {
                        next.add(e.getKey());
                    }
                }
            }
            frontier.clear();
            frontier.addAll(next);
            layer++;
        }
        if (visited != byLlmId.size()) {
            return Optional.empty();
        }

        for (Map.Entry<String, List<String>> e : llmDeps.entrySet()) {
            CraftTask.Step step = byLlmId.get(e.getKey());
            for (String dep : e.getValue()) {
                step.getDependencies().add(byLlmId.get(dep).getId());
            }
        }
        List<CraftTask.Step> steps = new ArrayList<>(byLlmId.values());
        steps.sort(Comparator.comparingInt(CraftTask.Step::getOrder));
        return Optional.of(steps);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * 动态调整计划（执行偏差时调用）
     *
     * @param plan      当前计划
     * @param deviation 偏差描述
     * @param action    调整动作：REVISE/EXPAND/COMPRESS/ABORT/CONTINUE
     * @return 调整后的计划
     */
    public CraftTask adjust(CraftTask plan, String deviation, AdjustmentAction action) {
        log.info("[AutoPlanner] 调整计划: action={} deviation='{}'", action, deviation);

        return switch (action) {
            case REVISE -> {
                // 修改当前步骤的目标，但不改变整体结构
                plan.getCurrentStep().setDescription(plan.getCurrentStep().getDescription() + "\n【调整】" + deviation);
                yield plan;
            }
            case EXPAND -> {
                // 在当前步骤后插入子步骤
                List<CraftTask.Step> subSteps = decompose(plan.getCurrentStep());
                int idx = plan.getSteps().indexOf(plan.getCurrentStep());
                plan.getSteps().addAll(idx + 1, subSteps);
                yield plan;
            }
            case COMPRESS -> {
                // 合并后续步骤，跳过非关键步骤
                plan.getSteps().removeIf(s -> s.getPriority() == CraftTask.Step.Priority.LOW);
                yield plan;
            }
            case ABORT -> {
                plan.setStatus(CraftTask.Status.ABORTED);
                plan.setAbortReason(deviation);
                yield plan;
            }
            case CONTINUE -> plan; // 不做调整，继续执行
        };
    }

    // ==================== 规划模板 ====================

    private List<CraftTask.Step> planResearchReport(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("需求澄清", "明确报告主题、受众、篇幅、格式要求", 1).build());
        steps.add(step("信息检索", "多源信息收集（知识库+网络+工具）", 2)
                .addTool("web_search").addTool("knowledge_base").build());
        steps.add(step("数据收集", "收集统计数据、案例、图表数据", 2)
                .addTool("data_query").addTool("code_execute").build());
        steps.add(step("分析整理", "分析数据、提炼洞察、构建框架", 3).build());
        steps.add(step("内容撰写", "撰写报告正文，分章节输出", 4).build());
        steps.add(step("图表生成", "生成数据可视化图表", 4)
                .addTool("code_execute").build());
        steps.add(step("质量审查", "事实核查、一致性检查、来源审查", 5)
                .addCheckpoint(true).build());
        steps.add(step("格式优化", "调整格式、生成目录、排版优化", 6).build());
        steps.add(step("最终交付", "输出最终报告，附带来源引用", 7).build());
        return steps;
    }

    private List<CraftTask.Step> planComparativeAnalysis(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("确定对比对象", "明确需要对比的实体/方案/产品", 1).build());
        steps.add(step("建立对比维度", "确定对比标准（价格、性能、可靠性等）", 2).build());
        steps.add(step("信息收集", "收集各对象的详细数据", 3)
                .addTool("web_search").addTool("knowledge_base").build());
        steps.add(step("数据标准化", "统一数据口径、格式", 4)
                .addTool("code_execute").build());
        steps.add(step("对比分析", "按维度逐项对比，生成对比表", 5).build());
        steps.add(step("优劣势总结", "提炼各对象的优劣势", 6).build());
        steps.add(step("推荐结论", "给出推荐方案及理由", 7)
                .addCheckpoint(true).build());
        steps.add(step("交付", "输出对比分析报告", 8).build());
        return steps;
    }

    private List<CraftTask.Step> planCodeGeneration(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("需求分析", "明确功能需求、技术栈、约束条件", 1).build());
        steps.add(step("设计接口", "设计函数签名、类结构、API 接口", 2).build());
        steps.add(step("编写代码", "实现核心逻辑", 3)
                .addTool("code_execute").build());
        steps.add(step("单元测试", "编写并运行测试用例", 4)
                .addTool("code_execute").build());
        steps.add(step("代码审查", "检查代码质量、安全性", 5)
                .addCheckpoint(true).build());
        steps.add(step("文档生成", "生成代码注释和使用文档", 4).build());
        steps.add(step("交付", "输出完整代码包", 6).build());
        return steps;
    }

    private List<CraftTask.Step> planDataAnalysis(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("数据获取", "获取数据源（上传/查询/API）", 1)
                .addTool("data_query").build());
        steps.add(step("数据清洗", "处理缺失值、异常值、格式转换", 2)
                .addTool("code_execute").build());
        steps.add(step("探索性分析", "统计描述、分布分析、相关性分析", 3)
                .addTool("code_execute").build());
        steps.add(step("建模分析", "建立分析模型、预测模型", 4)
                .addTool("code_execute").build());
        steps.add(step("可视化", "生成图表、仪表盘", 4)
                .addTool("code_execute").build());
        steps.add(step("洞察提炼", "从数据中提取业务洞察", 5)
                .addCheckpoint(true).build());
        steps.add(step("报告撰写", "撰写数据分析报告", 6).build());
        return steps;
    }

    private List<CraftTask.Step> planDocumentCreation(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("需求确认", "确认文档类型、受众、风格、格式", 1).build());
        steps.add(step("大纲设计", "设计文档结构、章节、要点", 2).build());
        steps.add(step("内容撰写", "逐章节撰写内容", 3).build());
        steps.add(step("配图生成", "生成/插入图表和配图", 3)
                .addTool("canva").build());
        steps.add(step("排版优化", "调整格式、样式、字体", 4).build());
        steps.add(step("质量审查", "检查内容、格式、错别字", 5)
                .addCheckpoint(true).build());
        steps.add(step("交付", "输出最终文档", 6).build());
        return steps;
    }

    private List<CraftTask.Step> planTechBlogCrawl(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("发现文章", "解析 RSS/Sitemap 获取最新文章索引", 1)
                .addTool("blog_discovery").build());
        steps.add(step("抓取正文", "按 URL 白名单抓取博客正文", 2)
                .addTool("content_fetch").build());
        steps.add(step("翻译", "英译中并保留术语", 3)
                .addTool("tech_blog_translate").build());
        steps.add(step("摘要", "生成结构化中文摘要", 4)
                .addTool("tech_blog_summarize").build());
        steps.add(step("标签", "16 维语义标签分类", 5)
                .addTool("tech_blog_tag").build());
        steps.add(step("质量审查", "Reviewer 四维度评分", 6)
                .addCheckpoint(true).build());
        steps.add(step("索引", "写入 MySQL + Milvus", 7).build());
        steps.add(step("导出", "可选生成离线站点", 8)
                .addTool("static_site_generate").build());
        return steps;
    }

    private List<CraftTask.Step> planGeneric(String goal) {
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step("理解目标", "分析用户需求，明确最终交付物", 1).build());
        steps.add(step("信息收集", "收集完成任务所需的信息", 2)
                .addTool("web_search").addTool("knowledge_base").build());
        steps.add(step("执行处理", "执行核心处理逻辑", 3).build());
        steps.add(step("结果验证", "验证结果质量", 4)
                .addCheckpoint(true).build());
        steps.add(step("交付", "输出最终结果", 5).build());
        return steps;
    }

    // ==================== 辅助方法 ====================

    private CraftTask.TaskType classifyTaskType(String goal) {
        String g = goal.toLowerCase();
        if (g.contains("报告") || g.contains("研究") || g.contains("调研")) return CraftTask.TaskType.RESEARCH_REPORT;
        if (g.contains("对比") || g.contains("比较") || g.contains("vs") || g.contains("区别")) return CraftTask.TaskType.COMPARATIVE_ANALYSIS;
        if (g.contains("代码") || g.contains("程序") || g.contains("开发") || g.contains("实现")) return CraftTask.TaskType.CODE_GENERATION;
        if (g.contains("数据") || g.contains("分析") || g.contains("统计") || g.contains("图表")) return CraftTask.TaskType.DATA_ANALYSIS;
        if (g.contains("文档") || g.contains("ppt") || g.contains("幻灯片") || g.contains("写作")) return CraftTask.TaskType.DOCUMENT_CREATION;
        if (g.contains("抓") || g.contains("博客") || g.contains("tech blog") || g.contains("crawl")) return CraftTask.TaskType.TECH_BLOG_CRAWL;
        return CraftTask.TaskType.GENERIC;
    }

    private void distributeBudget(List<CraftTask.Step> steps, Map<String, Object> budget) {
        int totalTokens = (Integer) budget.getOrDefault("tokens", defaultTokenBudget);
        int totalTime = (Integer) budget.getOrDefault("timeMs", defaultTimeBudgetMs);
        // 按步骤数量平均分配，关键步骤（检查点前）分配更多
        int baseTokens = totalTokens / steps.size();
        for (CraftTask.Step step : steps) {
            int multiplier = step.isCheckpoint() ? 2 : 1;
            step.setTokenBudget(baseTokens * multiplier);
            step.setTimeBudget(totalTime / steps.size() * multiplier);
        }
    }

    /**
     * 模板 DAG：order 相同的步骤属于同一阶段并行执行，每个步骤依赖上一阶段的全部步骤。
     */
    static void buildDependencies(List<CraftTask.Step> steps) {
        TreeMap<Integer, List<CraftTask.Step>> stages = new TreeMap<>();
        for (CraftTask.Step s : steps) {
            stages.computeIfAbsent(s.getOrder(), k -> new ArrayList<>()).add(s);
        }
        List<CraftTask.Step> previous = List.of();
        for (List<CraftTask.Step> stage : stages.values()) {
            for (CraftTask.Step s : stage) {
                for (CraftTask.Step p : previous) {
                    s.getDependencies().add(p.getId());
                }
            }
            previous = stage;
        }
    }

    private Map<String, Object> calculateEstimatedBudget(List<CraftTask.Step> steps) {
        int totalTokens = steps.stream().mapToInt(CraftTask.Step::getTokenBudget).sum();
        int totalTime = steps.stream().mapToInt(CraftTask.Step::getTimeBudget).sum();
        Map<String, Object> estimated = new HashMap<>();
        estimated.put("estimatedTokens", totalTokens);
        estimated.put("estimatedTimeMs", totalTime);
        return estimated;
    }

    /**
     * 应用 RL 策略建议调整计划（可选）
     *
     * <p>根据 RL 策略建议，调整步骤中的工具选择或优先级。</p>
     *
     * @param plan 当前计划
     */
    private void applyRlSuggestion(CraftTask plan) {
        // 构建初始状态（规划阶段，尚未执行）
        State state = State.builder()
                .taskType(plan.getTaskType() != null ? plan.getTaskType().name() : "GENERIC")
                .currentStepIndex(0)
                .totalSteps(plan.getSteps() != null ? plan.getSteps().size() : 1)
                .tokenUsageRatio(0.0)
                .timeUsageRatio(0.0)
                .historicalSuccessRate(0.5)
                .availableTools(plan.getSteps().stream()
                        .flatMap(s -> s.getTools().stream())
                        .distinct()
                        .toList())
                .hasReplanned(false)
                .hasSafetyTriggered(false)
                .avgUserRating(0.0)
                .stepPriority("MEDIUM")
                .build();

        Action rlAction = rlAgent.selectAction(state);
        log.info("[AutoPlanner] RL 策略建议: action={}, confidence={}",
                rlAction.getType(), rlAction.getConfidence());

        // 根据动作类型调整计划
        switch (rlAction.getType()) {
            case SELECT_TOOL -> {
                if (rlAction.getParameter() != null && !plan.getSteps().isEmpty()) {
                    // 将 RL 建议的工具加入首步骤的工具列表（若不存在）
                    String suggestedTool = rlAction.getParameter();
                    CraftTask.Step firstStep = plan.getSteps().get(0);
                    if (!firstStep.getTools().contains(suggestedTool)) {
                        firstStep.getTools().add(suggestedTool);
                        log.info("[AutoPlanner] RL 建议添加工具: step={}, tool={}",
                                firstStep.getName(), suggestedTool);
                    }
                }
            }
            case MODIFY_PLAN -> {
                // RL 建议精简计划：降低非关键步骤优先级
                for (CraftTask.Step step : plan.getSteps()) {
                    if (!step.isCheckpoint() && step.getPriority() != CraftTask.Step.Priority.HIGH) {
                        step.setPriority(CraftTask.Step.Priority.LOW);
                        log.debug("[AutoPlanner] RL 建议降低步骤优先级: step={}", step.getName());
                    }
                }
            }
            case ADJUST_MODEL -> {
                // 将模型调整建议存入计划 metadata
                if (plan.getEstimatedBudget() == null) {
                    plan.setEstimatedBudget(new HashMap<>());
                }
                plan.getEstimatedBudget().put("rlSuggestedModel", rlAction.getParameter());
            }
            case REQUEST_NEGOTIATION -> {
                // 在首个检查点步骤设置协商标记
                for (CraftTask.Step step : plan.getSteps()) {
                    if (step.isCheckpoint()) {
                        step.setDescription(step.getDescription() + " [RL建议: 增加人机协商点]");
                        break;
                    }
                }
            }
            case CONTINUE -> {
                // 保持默认计划不变
                log.debug("[AutoPlanner] RL 建议保持默认计划");
            }
        }
    }

    private List<CraftTask.Step> decompose(CraftTask.Step step) {
        // 将一个步骤分解为子步骤
        List<CraftTask.Step> steps = new ArrayList<>();
        steps.add(step(step.getName() + "-子步骤1", "细化执行", step.getOrder() + 1).build());
        steps.add(step(step.getName() + "-子步骤2", "细化执行", step.getOrder() + 2).build());
        return steps;
    }

    private StepBuilder step(String name, String description, int order) {
        return new StepBuilder(name, description, order);
    }

    // ==================== 内部类 ====================

    @Data
    public static class StepBuilder {
        private final CraftTask.Step step;

        public StepBuilder(String name, String description, int order) {
            this.step = new CraftTask.Step();
            step.setId(UUID.randomUUID().toString());
            step.setName(name);
            step.setDescription(description);
            step.setOrder(order);
            step.setStatus(CraftTask.Step.Status.PENDING);
            step.setPriority(CraftTask.Step.Priority.MEDIUM);
            step.setTools(new ArrayList<>());
            step.setDependencies(new ArrayList<>());
            step.setTokenBudget(0);
            step.setTimeBudget(0);
            step.setCheckpoint(false);
        }

        public StepBuilder addTool(String tool) {
            step.getTools().add(tool);
            return this;
        }

        public StepBuilder addCheckpoint(boolean isCheckpoint) {
            step.setCheckpoint(isCheckpoint);
            return this;
        }

        public StepBuilder setPriority(CraftTask.Step.Priority priority) {
            step.setPriority(priority);
            return this;
        }

        public CraftTask.Step build() {
            return step;
        }
    }

    public enum AdjustmentAction {
        REVISE, EXPAND, COMPRESS, ABORT, CONTINUE
    }
}

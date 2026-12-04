package com.simon.agentcraft.agent;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.abtest.ExperimentRouter;
import com.simon.agentcraft.abtest.entity.AbExperimentEvent;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import com.simon.agentcraft.abtest.service.AbExperimentEventService;
import com.simon.agentcraft.entity.KbChunk;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessAction;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.loop.reflection.ReflectionLoop;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.KbChunkMapper;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mcp.DocSearchTool;
import com.simon.agentcraft.mcp.KeywordSearchTool;
import com.simon.agentcraft.mcp.MemoryTool;
import com.simon.agentcraft.mcp.WebSearchTool;
import com.simon.agentcraft.retrieval.ContextCompressor;
import com.simon.agentcraft.service.knowledge.DocumentExtractor;
import com.simon.agentcraft.service.knowledge.TextChunker;
import com.simon.agentcraft.service.rag.*;
import com.simon.agentcraft.support.KbIdsParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import reactor.core.scheduler.Schedulers;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AgentCraft-Claw ReAct Agent 核心执行器
 *
 * 执行流程（ReAct 模式）：
 *   1. 意图识别（QueryRouter）
 *   2. 根据意图选择工具（Tool Selection）
 *   3. 多路召回（VectorRetriever + BM25Retriever + WebSearch[可选]）
 *   4. RRF 融合
 *   5. Cross-Encoder 重排序
 *   6. 上下文压缩（ContextCompressor）
 *   7. LLM 流式生成
 *   8. 自纠错（SelfReflection，最多 MAX_REFLECTION_ROUNDS 轮）
 *   9. 持久化（qa_conversation + qa_message）+ SSE 输出
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CraftEngine {

    private static final int DEFAULT_DOCUMENT_SCOPE_CHUNK_BUDGET = 18;

    /** LLM 驱动检索阶段的 System Prompt */
    private static final String AGENT_RETRIEVAL_SYSTEM_PROMPT = """
            你是知识检索助手，负责调用工具收集与用户问题相关的信息。

            调用规则：
            - 默认调用 doc_search（语义检索），topK 设为 15，kbIds 留空
            - 条款/法规/编号/精确术语查询：同时调用 keyword_search，kbIds 留空
            - 问题涉及最新动态、时效性信息（含年份/近期/最新等词）：同时调用 web_search，maxResults 设为 5
            - 追问/个性化问题：先调用 recall_memory，userId 和 topic 留空
            - 不要生成最终答案，工具调用完成后只需回复"检索完成"
            """;

    // ==================== 依赖注入 ====================
    private final QueryRouter        queryRouter;
    private final SelectedDocumentScopeDecider selectedDocumentScopeDecider;
    private final ExplicitMemoryExtractor explicitMemoryExtractor;
    private final SelfReflection     selfReflection;
    private final VectorRetriever    vectorRetriever;
    private final BM25Retriever      bm25Retriever;
    private final RRFFusion          rrfFusion;
    private final CrossEncoderReranker reranker;
    private final QueryRewriter      queryRewriter;
    private final ContextCompressor  contextCompressor;
    private final AiConfigHolder     aiConfigHolder;
    private final PromptAssembler    promptAssembler;
    private final SafetyGuard        safetyGuard;
    private final RagCacheService    ragCacheService;
    private final SourcePayloadFactory sourcePayloadFactory;
    private final MetricsService     metricsService;
    private final ProvenanceService  provenanceService;
    private final HarnessEngine      harnessEngine;
    private final ReflectionLoop     reflectionLoop;
    private final ExperimentRouter   experimentRouter;
    private final AbExperimentEventService abExperimentEventService;

    // MCP Tools
    private final DocSearchTool      docSearchTool;
    private final KeywordSearchTool  keywordSearchTool;
    private final WebSearchTool      webSearchTool;
    private final MemoryTool         memoryTool;
    private final ToolCallbackProvider toolCallbackProvider;
    private final DocumentExtractor  documentExtractor;
    private final TextChunker        textChunker;

    // Mappers
    private final KbChunkMapper         kbChunkMapper;
    private final QaConversationMapper  qaConversationMapper;
    private final QaMessageMapper       qaMessageMapper;
    private final KbKnowledgeBaseMapper kbKnowledgeBaseMapper;
    private final SysUserMapper         sysUserMapper;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /** 每批缓存命中模拟流式字符数 */
    private static final int CACHE_CHUNK_SIZE = 30;

    /** 读取用户在个人资料页保存的补充画像；用户不存在或读取失败时不影响问答。 */
    String loadUserProfile(String userId) {
        try {
            SysUser user = sysUserMapper.selectById(Long.valueOf(userId));
            return user != null ? user.getPreference() : null;
        } catch (Exception e) {
            log.debug("[CraftEngine] 读取用户画像失败 userId={}: {}", userId, e.getMessage());
            return null;
        }
    }

    // ==================== 主入口 ====================

    /**
     * 执行 Agent 推理（SSE 流式输出）
     *
     * @param userId         用户 ID（字符串，兼容 Long 和 UUID）
     * @param conversationId 会话 ID（null 时自动创建）
     * @param question       用户问题
     * @param emitter        SSE 发射器
     * @return 会话 ID
     */
    public Long execute(String userId, Long conversationId, String question, List<Long> kbIds, SseEmitter emitter) {
        long startTime = System.currentTimeMillis();
        AgentState state = new AgentState();
        state.setUserId(userId);
        state.setConversationId(conversationId);
        state.setQuery(question);
        state.setKbIds(kbIds != null ? new ArrayList<>(kbIds) : new ArrayList<>());
        state.setUserProfile(loadUserProfile(userId));

        // ① A/B 实验分流：按 model / prompt / rag_param 顺序尝试命中
        assignExperimentVariants(state, userId);
        applyRagParamOverrides(state);

        // ② 获取或创建会话
        QaConversation conversation = getOrCreateConversation(userId, conversationId, question, kbIds);
        state.setConversationId(conversation.getId());

        // ② 保存用户消息
        saveQaMessage(conversation.getId(), "user", question, null, null, null, null, null, null, null, null);

        // ③ 归一化 & 缓存频次检查
        String normalized = ragCacheService.normalize(question);
        long frequency = ragCacheService.incrementFrequency(normalized);
        log.info("[CraftEngine] 开始处理 conversationId={} freq={}", conversation.getId(), frequency);

        // ④ 缓存命中 → 模拟流式回放
        int freqThreshold = safeGetInt("cache.freq_threshold", 3, state);
        if (frequency >= freqThreshold) {
            RagCachedResult cached = ragCacheService.getCache(normalized, RagCacheScope.of(userId, kbIds));
            if (cached != null) {
                replayFromCache(conversation, cached, startTime, emitter, state);
                return conversation.getId();
            }
        }

        // ⑤ 执行 ReAct 推理循环
        try {
            runReActLoop(state, conversation, startTime, emitter, normalized, frequency);
        } catch (Exception e) {
            log.error("[CraftEngine] 推理执行异常", e);
            sendSseEvent(emitter, "error", Map.of("message", "系统异常：" + e.getMessage()));
            emitter.completeWithError(e);
        }

        return conversation.getId();
    }

    // ==================== ReAct 推理循环 ====================

    private void runReActLoop(AgentState state,
                               QaConversation conversation,
                               long startTime,
                               SseEmitter emitter,
                               String normalized,
                               long frequency) {
        String question = state.getQuery();

        // ===== Thought 1：Query 改写 =====
        addTrace(state, 1, "改写查询，提升检索召回率",
                "QueryRewriter.rewrite", question, null);

        String rewrittenQuery = queryRewriter.rewrite(question);
        state.setRewrittenQuery(rewrittenQuery);

        updateTrace(state, 1, "改写完成：" + rewrittenQuery);
        sendSseEvent(emitter, "rewrite", Map.of(
                "original", question,
                "rewritten", rewrittenQuery
        ));

        // ===== Thought 2：文档直读 & 显式记忆写入 =====
        boolean documentScopedRetrieval = selectedDocumentScopeDecider.shouldDirectRead(state.getKbIds(), question);
        state.setDocumentScopedRetrieval(documentScopedRetrieval);

        Map<String, Object> explicitMemory = explicitMemoryExtractor.extract(question);
        if (!explicitMemory.isEmpty()) {
            long t0 = System.currentTimeMillis();
            Map<String, Object> storeResult = memoryTool.storeFor(state.getUserId(), explicitMemory);
            state.getMemoryContext().putAll(explicitMemory);
            recordMcpCall(state, MemoryTool.STORE_TOOL_NAME,
                    Map.of("userId", state.getUserId(), "prefs", explicitMemory),
                    storeResult,
                    System.currentTimeMillis() - t0);
        }

        // ===== Thought 3：LLM 驱动工具选择 & 多路召回 =====
        addTrace(state, 3, "LLM 决策工具选择并执行多路检索",
                "ChatClient.toolCalling", rewrittenQuery, null);

        long retrievalStart = System.currentTimeMillis();
        List<RetrievedChunk> allChunks;
        if (documentScopedRetrieval) {
            allChunks = retrieveSelectedDocumentChunks(state);
            if (allChunks.isEmpty()) {
                state.setDocumentScopedRetrieval(false);
                updateTrace(state, 3, "文档直读未提取到内容，回退到 LLM 驱动检索");
                allChunks = llmDrivenRetrieve(state, rewrittenQuery, emitter);
            }
        } else {
            allChunks = llmDrivenRetrieve(state, rewrittenQuery, emitter);
        }
        metricsService.record(MetricsService.RAG_RETRIEVAL_DURATION,
                System.currentTimeMillis() - retrievalStart,
                "mode", documentScopedRetrieval ? "selected_document" : "agent_react");

        updateTrace(state, 3, "召回完成，共 " + allChunks.size() + " 条切片，工具：" + state.getSelectedTools());
        sendSseEvent(emitter, "retrieval", Map.of(
                "totalCount", allChunks.size(),
                "tools", state.getSelectedTools(),
                "mode", state.isDocumentScopedRetrieval() ? "selected_document" : "llm_driven"
        ));

        // ===== Thought 4：RRF 融合 + 重排序 =====
        addTrace(state, 4, "融合多路结果，重排序取 Top-K",
                "RRFFusion+Reranker", rewrittenQuery, null);

        int rrfTopN    = safeGetInt("rag.rrf_top_n", 15, state);
        int rerankTopK = safeGetInt("rag.rerank_top_k", 6, state);

        // 将 allChunks 拆回向量和 BM25 两路（简化处理：按 source 分组后传入 RRF）
        List<RetrievedChunk> vectorPart = allChunks.stream()
                .filter(c -> c.getSource() == RetrievedChunk.Source.VECTOR
                          || c.getSource() == RetrievedChunk.Source.HYBRID)
                .collect(Collectors.toList());
        List<RetrievedChunk> bm25Part = allChunks.stream()
                .filter(c -> c.getSource() == RetrievedChunk.Source.BM25)
                .collect(Collectors.toList());
        List<RetrievedChunk> webPart = allChunks.stream()
                .filter(c -> c.getSource() == RetrievedChunk.Source.WEB)
                .collect(Collectors.toList());

        List<RetrievedChunk> fused;
        List<RetrievedChunk> reranked;
        if (state.isDocumentScopedRetrieval()) {
            fused = new ArrayList<>(allChunks);
            reranked = assignSequentialScores(new ArrayList<>(allChunks));
        } else {
            fused = rrfFusion.fuse(vectorPart, bm25Part, rrfTopN);
            List<RetrievedChunk> rerankCandidates = mergeForRerank(fused, webPart);
            reranked = reranker.rerank(rewrittenQuery, rerankCandidates, rerankTopK);
        }

        // 补全文档名
        enrichSourceNames(reranked);

        // 上下文压缩
        int maxTokens = state.isDocumentScopedRetrieval()
                ? safeGetInt("rag.document_scope_max_tokens", 5000, state)
                : safeGetInt("rag.context_max_tokens", 3000, state);
        List<RetrievedChunk> compressed = contextCompressor.compress(reranked, rewrittenQuery, maxTokens);
        state.setRetrievedChunks(compressed);

        updateTrace(state, 4, "重排序后 " + reranked.size() + " 条，压缩后 " + compressed.size() + " 条");
        sendSseEvent(emitter, "rerank", Map.of("topK", reranked.size(), "compressed", compressed.size()));

        // ===== Thought 5：安全检查 + Prompt 组装 =====
        addTrace(state, 5, "安全评估 & 组装 Prompt",
                "SafetyGuard+PromptAssembler", question, null);

        boolean isEmergency = safetyGuard.isEmergency(question);
        boolean needsFallback = safetyGuard.needsFallback(compressed);
        String history = buildConversationHistory(conversation.getId());
        AbExperimentVariant promptVariant = state.getAbExperimentVariants().get("prompt");
        String prompt = needsFallback
                ? promptAssembler.assembleFallback(question, history)
                : promptAssembler.assembleWithVariant(question, compressed, state.getMemoryContext(), state.getUserProfile(), history, promptVariant);

        updateTrace(state, 5, String.format("isEmergency=%b needsFallback=%b", isEmergency, needsFallback));

        // ===== Thought 6：LLM 生成 + 自纠错（ReAct Loop）=====
        addTrace(state, 6, "调用 LLM 流式生成答案",
                "LLM.streamingGenerate", prompt.substring(0, Math.min(100, prompt.length())) + "...", null);

        sendSseEvent(emitter, "start", Map.of("message", "开始生成..."));

        // 构建检索日志，供 done 事件使用
        Map<String, Object> retrievalLog = buildRetrievalLog(state, question, rewrittenQuery,
                vectorPart.size(), bm25Part.size(), webPart.size(), fused.size(), reranked.size());

        // ===== Spring AI Reactor 流式生成（完全异步订阅，不阻塞 Tomcat 工作线程） =====
        final StringBuilder answerBuilder = new StringBuilder();
        final List<Map<String, Object>> sources = sourcePayloadFactory.build(compressed);
        final GenerationContext ctx = new GenerationContext(
                state, conversation, question, compressed, rewrittenQuery,
                isEmergency, needsFallback, sources, retrievalLog,
                normalized, frequency, startTime, emitter
        );

        final long[] firstTokenTime = { -1 };
        final long generationStart = System.currentTimeMillis();
        final org.springframework.ai.chat.model.ChatModel generationModel =
                aiConfigHolder.getModelByVariant(state.getAbExperimentVariants().get("model"));

        generationModel
                .stream(new org.springframework.ai.chat.prompt.Prompt(prompt))
                .publishOn(Schedulers.boundedElastic())
                .doOnNext(chatResponse -> {
                    String token = chatResponse.getResult().getOutput().getText();
                    if (token != null && !token.isEmpty()) {
                        if (firstTokenTime[0] < 0) {
                            firstTokenTime[0] = System.currentTimeMillis() - generationStart;
                            metricsService.record(MetricsService.LLM_FIRST_TOKEN_LATENCY,
                                    firstTokenTime[0], "mode", "agent_react");
                        }
                        answerBuilder.append(token);
                        sendSseEvent(emitter, "token", Map.of("content", token));
                    }
                })
                .doOnError(error -> {
                    log.error("[CraftEngine] LLM生成失败", error);
                    metricsService.record(MetricsService.LLM_GENERATION_DURATION,
                            System.currentTimeMillis() - generationStart, "mode", "agent_react", "status", "error");
                    sendSseEvent(emitter, "error", Map.of("message", "生成失败：" + error.getMessage()));
                    emitter.completeWithError(error);
                })
                .doOnComplete(() -> {
                    metricsService.record(MetricsService.LLM_GENERATION_DURATION,
                            System.currentTimeMillis() - generationStart, "mode", "agent_react", "status", "success");
                    finalizeGeneratedAnswer(answerBuilder.toString(), ctx);
                })
                .subscribe();
    }

    // ==================== LLM 驱动检索 ====================

    /**
     * 使用 ChatClient + ToolCallbackProvider 让 LLM 动态决定调用哪些工具、调用几次。
     * 工具执行时通过 AgentToolContext（ThreadLocal）收集 RetrievedChunk。
     * 若 LLM tool-calling 失败则降级为规则路由的 multiRetrieve。
     */
    private List<RetrievedChunk> llmDrivenRetrieve(AgentState state,
                                                    String rewrittenQuery,
                                                    SseEmitter emitter) {
        sendSseEvent(emitter, "thinking", Map.of(
                "step", "tool_selection",
                "message", "Agent 正在分析问题并选择检索工具..."
        ));

        AgentToolContext.activate(state.getKbIds(), state.getUserId());
        try {
            ChatClient agentClient = ChatClient.builder(aiConfigHolder.getChatModel())
                    .defaultSystem(AGENT_RETRIEVAL_SYSTEM_PROMPT)
                    .defaultTools(toolCallbackProvider)
                    .build();

            agentClient.prompt()
                    .user(rewrittenQuery)
                    .call()
                    .content();

            List<RetrievedChunk> chunks = AgentToolContext.get().getChunks();
            Map<String, Object> memory   = AgentToolContext.get().getMemoryContext();
            List<String> calledTools     = AgentToolContext.get().getCalledTools();

            if (!memory.isEmpty()) {
                state.getMemoryContext().putAll(memory);
            }
            state.setSelectedTools(calledTools);
            state.setIntentType("llm_driven");

            // 记录 MCP 调用到 state（供前端展示）
            for (String tool : calledTools) {
                recordMcpCall(state, tool,
                        Map.of("query", rewrittenQuery),
                        chunks.stream().filter(c -> toolMatchesSource(c, tool)).count() + " chunks",
                        0L);
            }

            sendSseEvent(emitter, "intent", Map.of(
                    "intentType", "llm_driven",
                    "tools", calledTools,
                    "confidence", 1.0
            ));

            log.info("[CraftEngine] LLM驱动检索完成: tools={} chunks={}", calledTools, chunks.size());
            return chunks;

        } catch (Exception e) {
            log.warn("[CraftEngine] LLM驱动工具调用失败，降级为规则检索: {}", e.getMessage());
            // 降级：用 QueryRouter 规则路由 + 直接 Java 调用
            return fallbackMultiRetrieve(state, rewrittenQuery, emitter);
        } finally {
            AgentToolContext.clear();
        }
    }

    private boolean toolMatchesSource(RetrievedChunk chunk, String toolName) {
        if (chunk.getSource() == null) return false;
        return switch (toolName) {
            case DocSearchTool.TOOL_NAME     -> chunk.getSource() == RetrievedChunk.Source.VECTOR
                                             || chunk.getSource() == RetrievedChunk.Source.HYBRID;
            case KeywordSearchTool.TOOL_NAME -> chunk.getSource() == RetrievedChunk.Source.BM25;
            case WebSearchTool.TOOL_NAME     -> chunk.getSource() == RetrievedChunk.Source.WEB;
            default -> false;
        };
    }

    /**
     * 降级路径：规则意图识别 + 直接 Java 方法调用（原有逻辑）
     */
    private List<RetrievedChunk> fallbackMultiRetrieve(AgentState state,
                                                        String rewrittenQuery,
                                                        SseEmitter emitter) {
        QueryRouter.IntentResult intentResult = queryRouter.route(rewrittenQuery);
        state.setIntentType(intentResult.getIntentType());
        state.setSelectedTools(new ArrayList<>(intentResult.getTools()));

        sendSseEvent(emitter, "intent", Map.of(
                "intentType", intentResult.getIntentType(),
                "tools", intentResult.getTools(),
                "confidence", intentResult.getConfidence()
        ));

        return multiRetrieve(state, rewrittenQuery, emitter);
    }

    // ==================== 多路召回（降级路径）====================

    /**
     * 根据意图选用工具执行多路召回（降级使用，直接 Java 调用）
     */
    private List<RetrievedChunk> multiRetrieve(AgentState state,
                                                String rewrittenQuery,
                                                SseEmitter emitter) {
        List<String> tools = state.getSelectedTools();
        List<RetrievedChunk> vectorResults = new ArrayList<>();
        List<RetrievedChunk> bm25Results   = new ArrayList<>();
        List<RetrievedChunk> webResults    = new ArrayList<>();

        int vectorTopK = safeGetInt("rag.vector_top_k", 20, state);
        int bm25TopK   = safeGetInt("rag.bm25_top_k", 20, state);

        if (tools.contains(DocSearchTool.TOOL_NAME)) {
            long t0 = System.currentTimeMillis();
            vectorResults = docSearchTool.searchDocs(rewrittenQuery, vectorTopK, state.getKbIds());
            recordMcpCall(state, DocSearchTool.TOOL_NAME,
                    Map.of("query", rewrittenQuery, "topK", vectorTopK, "kbIds", state.getKbIds()),
                    vectorResults.size() + " chunks",
                    System.currentTimeMillis() - t0);
        }

        if (tools.contains(KeywordSearchTool.TOOL_NAME)) {
            long t0 = System.currentTimeMillis();
            bm25Results = keywordSearchTool.keywordSearch(rewrittenQuery, state.getKbIds(), null);
            recordMcpCall(state, KeywordSearchTool.TOOL_NAME,
                    Map.of("query", rewrittenQuery, "kbIds", state.getKbIds()),
                    bm25Results.size() + " chunks",
                    System.currentTimeMillis() - t0);
        }

        if (tools.contains(WebSearchTool.TOOL_NAME)) {
            long t0 = System.currentTimeMillis();
            webResults = webSearchTool.webSearch(rewrittenQuery, 5);
            recordMcpCall(state, WebSearchTool.TOOL_NAME,
                    Map.of("query", rewrittenQuery, "maxResults", 5),
                    webResults.size() + " results",
                    System.currentTimeMillis() - t0);
        }

        if (tools.contains(MemoryTool.RECALL_TOOL_NAME)) {
            long t0 = System.currentTimeMillis();
            Map<String, Object> memories = memoryTool.recallFor(state.getUserId(), null);
            state.setMemoryContext(new LinkedHashMap<>(memories));
            recordMcpCall(state, MemoryTool.RECALL_TOOL_NAME,
                    Map.of("userId", state.getUserId(), "topic", null),
                    memories,
                    System.currentTimeMillis() - t0);
        }

        // 合并所有结果
        List<RetrievedChunk> all = new ArrayList<>();
        all.addAll(vectorResults);
        all.addAll(bm25Results);
        all.addAll(webResults);
        return all;
    }

    private List<RetrievedChunk> retrieveSelectedDocumentChunks(AgentState state) {
        List<Long> kbIds = state.getKbIds();
        if (kbIds == null || kbIds.isEmpty()) {
            return List.of();
        }

        List<KbKnowledgeBase> docs = kbKnowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KbKnowledgeBase>()
                        .in(KbKnowledgeBase::getId, kbIds)
                        .eq(KbKnowledgeBase::getDeleted, 0)
                        .eq(KbKnowledgeBase::getStatus, "ready")
                        .orderByAsc(KbKnowledgeBase::getId)
        );
        if (docs.isEmpty()) {
            return List.of();
        }

        int totalBudget = safeGetInt("rag.document_scope_chunk_budget", DEFAULT_DOCUMENT_SCOPE_CHUNK_BUDGET, state);
        int perDocBudget = Math.max(4, Math.max(1, totalBudget / docs.size()));
        List<RetrievedChunk> result = new ArrayList<>();

        for (KbKnowledgeBase doc : docs) {
            List<RetrievedChunk> scopedChunks = loadChunksFromDocument(doc, perDocBudget);
            result.addAll(scopedChunks);
        }

        recordMcpCall(state, "selected_document_scope",
                Map.of("kbIds", kbIds, "mode", "direct_read", "budget", totalBudget),
                result.size() + " chunks",
                0L);
        return assignSequentialScores(result);
    }

    private List<RetrievedChunk> loadChunksFromDocument(KbKnowledgeBase doc, int chunkBudget) {
        List<KbChunk> persistedChunks = kbChunkMapper.selectList(
                new LambdaQueryWrapper<KbChunk>()
                        .eq(KbChunk::getKbId, doc.getId())
                        .orderByAsc(KbChunk::getChunkIndex)
        );
        if (!persistedChunks.isEmpty()) {
            return sampleEvenly(persistedChunks, chunkBudget).stream()
                    .map(chunk -> toRetrievedChunk(chunk, doc))
                    .collect(Collectors.toList());
        }

        if (doc.getFileUrl() == null || doc.getFileUrl().isBlank()) {
            return List.of();
        }

        Path filePath = Paths.get(uploadPath, doc.getFileUrl());
        if (!Files.exists(filePath)) {
            log.warn("[CraftEngine] 选中文档直读失败，文件不存在: kbId={}, path={}", doc.getId(), filePath.toAbsolutePath());
            return List.of();
        }

        try (InputStream inputStream = Files.newInputStream(filePath)) {
            String text = documentExtractor.extract(inputStream, doc.getFileType());
            if (text == null || text.isBlank()) {
                return List.of();
            }
            List<TextChunker.TextChunk> chunks = textChunker.chunk(text, doc.getId(), doc.getCategory());
            return sampleEvenly(chunks, chunkBudget).stream()
                    .map(chunk -> toRetrievedChunk(chunk, doc))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("[CraftEngine] 选中文档直读失败: kbId={}, error={}", doc.getId(), e.getMessage());
            return List.of();
        }
    }

    private RetrievedChunk toRetrievedChunk(KbChunk chunk, KbKnowledgeBase doc) {
        RetrievedChunk retrieved = new RetrievedChunk();
        retrieved.setId("selected_doc_" + doc.getId() + "_" + chunk.getChunkIndex());
        retrieved.setContent(chunk.getContent());
        retrieved.setKnowledgeBaseId(doc.getId());
        retrieved.setSourceName(doc.getName());
        retrieved.setSourceRef(doc.getFileUrl());
        retrieved.setCategory(doc.getCategory());
        retrieved.setSource(RetrievedChunk.Source.HYBRID);
        applyChunkMetadata(retrieved, chunk.getMetadata());
        return retrieved;
    }

    private RetrievedChunk toRetrievedChunk(TextChunker.TextChunk chunk, KbKnowledgeBase doc) {
        RetrievedChunk retrieved = new RetrievedChunk();
        retrieved.setId("selected_doc_" + doc.getId() + "_" + chunk.getChunkIndex());
        retrieved.setContent(chunk.getContent());
        retrieved.setKnowledgeBaseId(doc.getId());
        retrieved.setSourceName(doc.getName());
        retrieved.setSourceRef(doc.getFileUrl());
        retrieved.setCategory(doc.getCategory());
        retrieved.setContentType(chunk.getContentType());
        retrieved.setChapter(chunk.getChapter());
        retrieved.setPageNumber(chunk.getPageNumber());
        retrieved.setSource(RetrievedChunk.Source.HYBRID);
        return retrieved;
    }

    private void applyChunkMetadata(RetrievedChunk retrieved, String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return;
        }
        try {
            JSONObject metadata = JSON.parseObject(metadataJson);
            retrieved.setChapter(metadata.getString("chapter"));
            Integer pageNumber = metadata.getInteger("pageNumber");
            if (pageNumber != null) {
                retrieved.setPageNumber(pageNumber);
            }
            retrieved.setContentType(metadata.getString("contentType"));
        } catch (Exception e) {
            log.debug("[CraftEngine] 解析 chunk metadata 失败: {}", e.getMessage());
        }
    }

    private <T> List<T> sampleEvenly(List<T> items, int limit) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        if (items.size() <= limit) {
            return new ArrayList<>(items);
        }

        Set<Integer> indices = new LinkedHashSet<>();
        if (limit <= 1) {
            indices.add(items.size() / 2);
        } else {
            for (int i = 0; i < limit; i++) {
                int idx = (int) Math.round((double) i * (items.size() - 1) / (limit - 1));
                indices.add(idx);
            }
        }

        List<T> sampled = new ArrayList<>(indices.size());
        for (Integer idx : indices) {
            sampled.add(items.get(idx));
        }
        return sampled;
    }

    private List<RetrievedChunk> assignSequentialScores(List<RetrievedChunk> chunks) {
        for (int i = 0; i < chunks.size(); i++) {
            float score = Math.max(0.1f, 1.0f - i * 0.03f);
            chunks.get(i).setScore(score);
            chunks.get(i).setRerankScore(score);
            chunks.get(i).setRrfRank(i + 1);
        }
        return chunks;
    }

    // ==================== Self-Reflection ====================

    /**
     * 执行自纠错审查（最多 MAX_REFLECTION_ROUNDS 轮）
     * 若审查不通过则重新检索并重新生成（同步降级：取已有答案）
     */
    private String runSelfReflection(AgentState state,
                                      String question,
                                      List<RetrievedChunk> chunks,
                                      String answer,
                                      SseEmitter emitter) {
        String currentAnswer = answer;
        int round = 0;

        while (round < SelfReflection.MAX_REFLECTION_ROUNDS) {
            round++;
            state.setReflectionRound(round);

            SelfReflection.ReflectionResult result =
                    selfReflection.reflect(question, chunks, currentAnswer);

            state.setLastReflectionResult(result);
            state.setLastReflectionIssues(result.getIssues() != null ? result.getIssues() : List.of());

            metricsService.increment(MetricsService.RAG_REFLECTION_TOTAL,
                    "passed", String.valueOf(result.isPassed()));

            // 记录到日志
            Map<String, Object> log = new LinkedHashMap<>();
            log.put("round", round);
            log.put("passed", result.isPassed());
            log.put("confidence", result.getConfidence());
            log.put("reason", result.getReason());
            log.put("issues", result.getIssues());
            state.getReflectionLog().add(log);

            sendSseEvent(emitter, "reflection", Map.of(
                    "round", round,
                    "passed", result.isPassed(),
                    "confidence", result.getConfidence()
            ));

            if (result.isPassed()) {
                state.setReflectionPassed(true);
                return currentAnswer;
            }

            // 不通过：记录日志，保持原答案（流式模式下无法重新生成，返回原答案+说明）
            if (round < SelfReflection.MAX_REFLECTION_ROUNDS) {
                log.put("action", "答案质量不足，保持原回答");
            }
        }

        // 达到最大轮次：标记不通过
        state.setReflectionPassed(false);
        return currentAnswer;
    }

    // ==================== 缓存回放 ====================

    private void replayFromCache(QaConversation conversation,
                                  RagCachedResult cached,
                                  long startTime,
                                  SseEmitter emitter,
                                  AgentState state) {
        log.info("[CraftEngine] 缓存命中，回放 conversationId={}", conversation.getId());
        try {
            sendSseEvent(emitter, "rewrite", Map.of(
                    "original", cached.getRetrievalLog().getOrDefault("originalQuery", ""),
                    "rewritten", cached.getRewrittenQuery() != null ? cached.getRewrittenQuery() : "",
                    "fromCache", true
            ));
            sendSseEvent(emitter, "start", Map.of("message", "开始生成（缓存）..."));

            String answer = cached.getAnswer();
            for (int i = 0; i < answer.length(); i += CACHE_CHUNK_SIZE) {
                String chunk = answer.substring(i, Math.min(i + CACHE_CHUNK_SIZE, answer.length()));
                sendSseEvent(emitter, "token", Map.of("content", chunk));
            }

            int elapsed = (int) (System.currentTimeMillis() - startTime);
            String abExperimentsJson = buildAbExperimentsJson(state);
            saveQaMessage(conversation.getId(), "assistant", answer,
                    JSON.toJSONString(cached.getSources()),
                    JSON.toJSONString(cached.getProvenance()),
                    null, null, null,
                    cached.isFallback() ? 1 : 0,
                    elapsed, abExperimentsJson);

            updateConversation(conversation);

            // A/B 实验埋点（缓存命中也记录，value 仍为实际响应时间）
            recordExperimentEvents(state, String.valueOf(conversation.getId()), elapsed, cached.isFallback());

            Map<String, Object> donePayload = new LinkedHashMap<>();
            donePayload.put("sources", cached.getSources());
            donePayload.put("provenance", cached.getProvenance());
            donePayload.put("isFallback", cached.isFallback());
            donePayload.put("isEmergency", cached.isEmergency());
            donePayload.put("responseTime", elapsed);
            donePayload.put("conversationId", conversation.getId());
            donePayload.put("fromCache", true);
            sendSseEvent(emitter, "done", donePayload);

            emitter.complete();
        } catch (Exception e) {
            log.error("[CraftEngine] 缓存回放失败", e);
            emitter.completeWithError(e);
        }
    }

    // ==================== 数据库操作 ====================

    private QaConversation getOrCreateConversation(String userId, Long conversationId, String question, List<Long> kbIds) {
        Long userIdLong = parseUserId(userId);

        if (conversationId != null) {
            QaConversation existing = qaConversationMapper.selectById(conversationId);
            if (existing != null && userIdLong.equals(existing.getUserId())) {
                return existing;
            }
        }

        QaConversation conv = new QaConversation();
        conv.setUserId(userIdLong);
        conv.setTitle(question.length() > 20 ? question.substring(0, 20) + "..." : question);
        conv.setKbIds(KbIdsParser.toJson(kbIds));
        conv.setMessageCount(0);
        conv.setLastActive(LocalDateTime.now());
        qaConversationMapper.insert(conv);
        return conv;
    }

    private void saveQaMessage(Long conversationId, String role, String content,
                                String sources, String provenance, String agentTrace,
                                String mcpCalls, String reflectionLog,
                                Integer isFallback, Integer responseTime, String abExperiments) {
        try {
            QaMessage msg = new QaMessage();
            msg.setConversationId(conversationId);
            msg.setRole(role);
            msg.setContent(content);
            msg.setSources(sources);
            msg.setProvenance(provenance);
            msg.setAgentTrace(agentTrace);
            msg.setMcpCalls(mcpCalls);
            msg.setReflectionLog(reflectionLog);
            msg.setIsFallback(isFallback);
            msg.setResponseTime(responseTime);
            msg.setAbExperiments(abExperiments);
            msg.setFeedback(0);
            qaMessageMapper.insert(msg);
        } catch (Exception e) {
            log.warn("[CraftEngine] 保存 QaMessage 失败: {}", e.getMessage());
        }
    }

    private void updateConversation(QaConversation conv) {
        conv.setMessageCount(conv.getMessageCount() + 2);
        conv.setLastActive(LocalDateTime.now());
        qaConversationMapper.updateById(conv);
    }

    private String buildConversationHistory(Long conversationId) {
        List<QaMessage> messages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getConversationId, conversationId)
                        .orderByDesc(QaMessage::getCreateTime)
                        .last("LIMIT 6")
        );
        if (messages.isEmpty()) return "";
        Collections.reverse(messages);
        return messages.stream()
                .map(m -> ("user".equals(m.getRole()) ? "用户" : "助手") + "：" + m.getContent())
                .collect(Collectors.joining("\n"));
    }

    // ==================== 工具方法 ====================

    /** 批量补全文档名 */
    private void enrichSourceNames(List<RetrievedChunk> chunks) {
        Set<Long> kbIds = chunks.stream()
                .map(RetrievedChunk::getKnowledgeBaseId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (kbIds.isEmpty()) return;

        List<KbKnowledgeBase> kbList = kbKnowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KbKnowledgeBase>()
                        .in(KbKnowledgeBase::getId, kbIds)
                        .select(KbKnowledgeBase::getId, KbKnowledgeBase::getName)
        );
        Map<Long, String> nameMap = kbList.stream()
                .collect(Collectors.toMap(KbKnowledgeBase::getId, KbKnowledgeBase::getName));

        chunks.forEach(chunk -> {
            if (chunk.getKnowledgeBaseId() != null) {
                chunk.setSourceName(nameMap.getOrDefault(chunk.getKnowledgeBaseId(), "文档"));
            }
        });
    }

    private Map<String, Object> buildRetrievalLog(AgentState state,
                                                   String originalQuery,
                                                   String rewrittenQuery,
                                                   int vectorCount,
                                                   int bm25Count,
                                                   int webCount,
                                                   int rrfCount,
                                                   int rerankCount) {
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("originalQuery", originalQuery);
        log.put("rewrittenQuery", rewrittenQuery);
        log.put("intentType", state.getIntentType());
        log.put("selectedTools", state.getSelectedTools());
        log.put("retrievalMode", state.isDocumentScopedRetrieval() ? "selected_document" : "search");
        log.put("selectedKbIds", new ArrayList<>(state.getKbIds()));
        log.put("vectorResults", vectorCount);
        log.put("bm25Results", bm25Count);
        log.put("webResults", webCount);
        log.put("rrfCount", rrfCount);
        log.put("rerankTop", rerankCount);
        log.put("memoryKeys", new ArrayList<>(state.getMemoryContext().keySet()));
        return log;
    }

    private List<RetrievedChunk> mergeForRerank(List<RetrievedChunk> fused, List<RetrievedChunk> webResults) {
        Map<String, RetrievedChunk> merged = new LinkedHashMap<>();
        for (RetrievedChunk chunk : fused) {
            merged.put(buildChunkKey(chunk), chunk);
        }
        for (RetrievedChunk chunk : webResults) {
            merged.putIfAbsent(buildChunkKey(chunk), chunk);
        }
        return new ArrayList<>(merged.values());
    }

    private String buildChunkKey(RetrievedChunk chunk) {
        String content = chunk.getContent() != null ? chunk.getContent() : "";
        String sourceRef = chunk.getSourceRef() != null ? chunk.getSourceRef() : "";
        return chunk.getSource() + "|" + sourceRef + "|" + content.substring(0, Math.min(60, content.length()));
    }

    /** 向 agentTrace 追加一条思考记录 */
    private void addTrace(AgentState state, int step,
                           String thought, String action,
                           String actionInput, String observation) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("step", step);
        entry.put("thought", thought);
        entry.put("action", action);
        entry.put("actionInput", actionInput);
        entry.put("observation", observation);
        state.getAgentTrace().add(entry);
    }

    /** 更新最后一条 trace 的 observation */
    private void updateTrace(AgentState state, int step, String observation) {
        state.getAgentTrace().stream()
                .filter(e -> Integer.valueOf(step).equals(e.get("step")))
                .findFirst()
                .ifPresent(e -> e.put("observation", observation));
    }

    /** 记录 MCP Tool 调用 */
    private void recordMcpCall(AgentState state, String tool,
                                Object input, Object output, long latencyMs) {
        Map<String, Object> call = new LinkedHashMap<>();
        call.put("tool", tool);
        call.put("input", input);
        call.put("output", output);
        call.put("latencyMs", latencyMs);
        call.put("timestamp", System.currentTimeMillis());
        state.getMcpCalls().add(call);
    }

    /** 安全获取 int 配置，找不到时返回默认值；优先使用 A/B 实验覆盖 */
    private int safeGetInt(String key, int defaultValue, AgentState state) {
        try {
            if (state != null && state.getConfigOverrides().containsKey(key)) {
                return Integer.parseInt(state.getConfigOverrides().get(key));
            }
            return aiConfigHolder.getInt(key);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private int safeGetInt(String key, int defaultValue) {
        return safeGetInt(key, defaultValue, null);
    }

    /**
     * 尝试为用户分配各类型 A/B 实验 variant，并写入 AgentState。
     * 按 model -> prompt -> rag_param 顺序尝试，支持同时命中多个实验。
     */
    private void assignExperimentVariants(AgentState state, String userId) {
        String[] types = {"model", "prompt", "rag_param"};
        for (String type : types) {
            try {
                AbExperimentVariant variant = experimentRouter.assign(userId, type);
                if (variant != null) {
                    state.getAbExperimentVariants().put(type, variant);
                    log.info("[CraftEngine] 命中 A/B 实验: userId={} type={} variantId={}",
                            userId, type, variant.getId());
                }
            } catch (Exception e) {
                log.warn("[CraftEngine] A/B 实验分流异常: type={} error={}", type, e.getMessage());
            }
        }
    }

    /**
     * 解析并应用 rag_param 类型实验的参数覆盖。
     */
    private void applyRagParamOverrides(AgentState state) {
        AbExperimentVariant ragVariant = state.getAbExperimentVariants().get("rag_param");
        if (ragVariant == null || ragVariant.getRagParamOverrides() == null
                || ragVariant.getRagParamOverrides().isBlank()) {
            return;
        }
        try {
            Map<String, Object> parsed = JSON.parseObject(ragVariant.getRagParamOverrides());
            if (parsed != null) {
                parsed.forEach((k, v) -> {
                    if (v != null) {
                        state.getConfigOverrides().put(k, String.valueOf(v));
                    }
                });
            }
        } catch (Exception e) {
            log.warn("[CraftEngine] RAG 参数覆盖解析失败: {}", e.getMessage());
        }
    }

    /** 解析用户 ID（字符串 → Long） */
    private Long parseUserId(String userId) {
        if (userId == null) return 0L;
        try {
            return Long.parseLong(userId);
        } catch (NumberFormatException e) {
            return (long) userId.hashCode();
        }
    }

    /**
     * 构建 A/B 实验命中信息 JSON，用于写入 qa_message.ab_experiments。
     */
    private String buildAbExperimentsJson(AgentState state) {
        if (state.getAbExperimentVariants() == null || state.getAbExperimentVariants().isEmpty()) {
            return null;
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, AbExperimentVariant> entry : state.getAbExperimentVariants().entrySet()) {
            AbExperimentVariant variant = entry.getValue();
            if (variant == null) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", entry.getKey());
            item.put("experimentId", variant.getExperimentId());
            item.put("variantId", variant.getId());
            list.add(item);
        }
        return list.isEmpty() ? null : JSON.toJSONString(list);
    }

    /**
     * 记录 A/B 实验事件：impression（响应时间）与 fallback。
     * 对命中的每个 variant 各写入一条事件，便于独立聚合指标。
     */
    private void recordExperimentEvents(AgentState state, String sessionId, long responseTimeMs, boolean fallback) {
        if (state.getAbExperimentVariants() == null || state.getAbExperimentVariants().isEmpty()) {
            return;
        }
        Long userIdLong = parseUserId(state.getUserId());
        for (Map.Entry<String, AbExperimentVariant> entry : state.getAbExperimentVariants().entrySet()) {
            AbExperimentVariant variant = entry.getValue();
            if (variant == null || variant.getExperimentId() == null || variant.getId() == null) {
                continue;
            }
            try {
                abExperimentEventService.recordImpression(variant.getExperimentId(), variant.getId(), userIdLong, sessionId, responseTimeMs);
                if (fallback) {
                    abExperimentEventService.recordFallback(variant.getExperimentId(), variant.getId(), userIdLong, sessionId);
                }
            } catch (Exception e) {
                log.warn("[CraftEngine] A/B 实验事件记录失败: {}", e.getMessage());
            }
        }
    }

    private void finalizeGeneratedAnswer(String rawAnswer, GenerationContext ctx) {
        try {
            // ===== Self-Reflection 自纠错 =====
            String finalAnswer = runSelfReflection(ctx.state(), ctx.question(), ctx.compressed(), rawAnswer, ctx.emitter());

            // ===== Reflection Loop：根据自反思结果决定是否补充检索/生成 =====
            LoopContext reflectionCtx = buildReflectionLoopContext(ctx);
            reflectionCtx.setAttribute("reflectionResult", ctx.state().getLastReflectionResult());
            LoopOutcome reflectionOutcome = reflectionLoop.evaluate(reflectionCtx);

            if (reflectionOutcome.getStatus() == com.simon.agentcraft.loop.api.LoopStatus.RETRY
                    && reflectionLoop.shouldBroadenRetrieval(ctx.state().getLastReflectionIssues())) {
                // 触发补充检索（简化：在原检索结果上扩展 topK 并重新生成）
                log.info("[CraftEngine] Reflection Loop 触发补充检索: conversationId={}", ctx.conversation().getId());
                List<RetrievedChunk> broadened = broadenRetrieval(ctx);
                if (!broadened.isEmpty()) {
                    ctx.compressed().addAll(broadened);
                    String regenerated = regenerateAnswer(ctx);
                    if (regenerated != null && !regenerated.isBlank()) {
                        finalAnswer = regenerated;
                    }
                }
            }

            if (ctx.isEmergency())    finalAnswer += safetyGuard.getEmergencyWarning();
            if (ctx.needsFallback())  finalAnswer += safetyGuard.getFallbackNotice();

            ctx.state().setFinalAnswer(finalAnswer);
            updateTrace(ctx.state(), 6, "生成完成，长度=" + finalAnswer.length());

            // ===== Output Harness：输出安全审查 =====
            boolean outputBlocked = false;
            HarnessDecision outputDecision = harnessEngine.evaluateOutput(
                    String.valueOf(ctx.conversation().getId()), ctx.state().getUserId(), ctx.question(), finalAnswer);
            if (outputDecision.getAction() == HarnessAction.BLOCK) {
                log.warn("[CraftEngine] 输出被拦截: reason={}", outputDecision.getReason());
                finalAnswer = "输出内容被安全系统拦截，请尝试调整您的问题。";
                outputBlocked = true;
            } else if (outputDecision.getAction() == HarnessAction.WARN) {
                finalAnswer += "\n\n> ⚠️ " + outputDecision.getReason();
            }

            boolean finalFallback = ctx.needsFallback() || outputBlocked;

            // 答案溯源
            List<Map<String, Object>> provenance = provenanceService.extractProvenance(finalAnswer, ctx.compressed());

            // 写入缓存
            RagCachedResult cacheResult = new RagCachedResult(
                    finalAnswer, ctx.sources(), finalFallback, ctx.isEmergency(),
                    ctx.rewrittenQuery(), ctx.retrievalLog(), provenance);
            ragCacheService.putCacheIfFrequent(ctx.normalized(),
                    RagCacheScope.of(ctx.state().getUserId(), ctx.state().getKbIds()), cacheResult, ctx.frequency());

            // 持久化
            int elapsed = (int) (System.currentTimeMillis() - ctx.startTime());
            String abExperimentsJson = buildAbExperimentsJson(ctx.state());
            saveQaMessage(ctx.conversation().getId(), "assistant", finalAnswer,
                    JSON.toJSONString(ctx.sources()),
                    JSON.toJSONString(provenance),
                    JSON.toJSONString(ctx.state().getAgentTrace()),
                    JSON.toJSONString(ctx.state().getMcpCalls()),
                    JSON.toJSONString(ctx.state().getReflectionLog()),
                    finalFallback ? 1 : 0,
                    elapsed, abExperimentsJson);
            updateConversation(ctx.conversation());

            // A/B 实验埋点
            recordExperimentEvents(ctx.state(), String.valueOf(ctx.conversation().getId()), elapsed, finalFallback);

            // 发送完成事件
            Map<String, Object> donePayload = new LinkedHashMap<>();
            donePayload.put("sources", ctx.sources());
            donePayload.put("provenance", provenance);
            donePayload.put("isFallback", finalFallback);
            donePayload.put("isEmergency", ctx.isEmergency());
            donePayload.put("responseTime", elapsed);
            donePayload.put("conversationId", ctx.conversation().getId());
            donePayload.put("retrievalLog", ctx.retrievalLog());
            donePayload.put("agentTrace", ctx.state().getAgentTrace());
            donePayload.put("reflectionPassed", ctx.state().isReflectionPassed());
            donePayload.put("intentType", ctx.state().getIntentType());
            sendSseEvent(ctx.emitter(), "done", donePayload);
            ctx.emitter().complete();

        } catch (Exception error) {
            log.error("[CraftEngine] 生成后处理失败", error);
            sendSseEvent(ctx.emitter(), "error", Map.of("message", "生成后处理失败：" + error.getMessage()));
            ctx.emitter().completeWithError(error);
        }
    }

    private LoopContext buildReflectionLoopContext(GenerationContext ctx) {
        return LoopContext.builder()
                .craftId(String.valueOf(ctx.conversation().getId()))
                .userId(ctx.state().getUserId())
                .goal(ctx.question())
                .maxRounds(1)
                .build();
    }

    private List<RetrievedChunk> broadenRetrieval(GenerationContext ctx) {
        try {
            int extraTopK = safeGetInt("rag.vector_top_k", 20, ctx.state()) / 2;
            List<RetrievedChunk> extra = docSearchTool.searchDocs(ctx.rewrittenQuery(), extraTopK, ctx.state().getKbIds());
            // 去重
            List<RetrievedChunk> merged = new ArrayList<>(ctx.compressed());
            for (RetrievedChunk chunk : extra) {
                boolean exists = merged.stream().anyMatch(c ->
                        c.getContent() != null && c.getContent().equals(chunk.getContent()));
                if (!exists) {
                    merged.add(chunk);
                }
            }
            return new ArrayList<>(merged.subList(ctx.compressed().size(), merged.size()));
        } catch (Exception e) {
            log.warn("[CraftEngine] 补充检索失败: {}", e.getMessage());
            return List.of();
        }
    }

    private String regenerateAnswer(GenerationContext ctx) {
        try {
            String history = buildConversationHistory(ctx.conversation().getId());
            AbExperimentVariant promptVariant = ctx.state().getAbExperimentVariants().get("prompt");
            String prompt = promptAssembler.assembleWithVariant(
                    ctx.question(), ctx.compressed(), ctx.state().getMemoryContext(), ctx.state().getUserProfile(), history, promptVariant);
            return aiConfigHolder.getModelByVariant(ctx.state().getAbExperimentVariants().get("model"))
                    .call(new org.springframework.ai.chat.prompt.Prompt(prompt))
                    .getResult()
                    .getOutput()
                    .getText();
        } catch (Exception e) {
            log.warn("[CraftEngine] 重新生成失败: {}", e.getMessage());
            return null;
        }
    }

    private record GenerationContext(
            AgentState state,
            QaConversation conversation,
            String question,
            List<RetrievedChunk> compressed,
            String rewrittenQuery,
            boolean isEmergency,
            boolean needsFallback,
            List<Map<String, Object>> sources,
            Map<String, Object> retrievalLog,
            String normalized,
            long frequency,
            long startTime,
            SseEmitter emitter
    ) {}

    private void sendSseEvent(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(JSON.toJSONString(data)));
        } catch (Exception e) {
            log.warn("[CraftEngine] SSE发送失败 event={}: {}", event, e.getMessage());
        }
    }
}

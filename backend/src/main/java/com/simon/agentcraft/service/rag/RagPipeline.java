package com.simon.agentcraft.service.rag;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.graphrag.GraphRagService;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.Conversation;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.LlmCostTrackingService;
import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.entity.Message;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.ConversationMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.mapper.MessageMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RAG 核心流水线
 * 统一调度：Query改写 → 多路召回 → RRF融合 → Cross-Encoder重排序 → Prompt组装 → LLM流式生成 → 安全兜底
 *
 * <p>Phase 1 增强：
 * <ul>
 *   <li>Query Intent Cache：在 Query 改写前检查基于 Embedding 的意图缓存</li>
 *   <li>链路剪枝：简单查询跳过改写，空检索跳过 BM25，低分跳过压缩</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagPipeline {

    private final QueryRewriter queryRewriter;
    private final VectorRetriever vectorRetriever;
    private final BM25Retriever bm25Retriever;
    private final RRFFusion rrfFusion;
    private final CrossEncoderReranker reranker;
    private final PromptAssembler promptAssembler;
    private final SafetyGuard safetyGuard;
    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final RagCacheService ragCacheService;
    private final AiConfigHolder aiConfigHolder;
    private final MetricsService metricsService;
    private final ProvenanceService provenanceService;
    private final QueryIntentCacheService queryIntentCacheService;
    private final QueryComplexityAnalyzer queryComplexityAnalyzer;
    private final LlmCostTrackingService llmCostTrackingService;
    private final GraphRagService graphRagService;

    @Value("${graphrag.enabled:false}")
    private boolean graphRagEnabled;

    /**
     * QaMessageMapper 双写（Phase 2 新表）
     * 使用 @org.springframework.beans.factory.annotation.Autowired(required = false) 保持向后兼容
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private QaMessageMapper qaMessageMapper;

    /** 缓存命中时每批发送的字符数（模拟流式输出） */
    private static final int CACHE_CHUNK_SIZE = 30;

    /**
     * 完整 RAG 流水线（SSE 流式输出），不限定知识库范围。
     */
    public Long execute(Long userId, Long conversationId, String question,
                        String userProfile, SseEmitter emitter) {
        return execute(userId, conversationId, question, null, userProfile, emitter);
    }

    /**
     * 异步 RAG 流水线（无 SSE，供 MQ 消费者调用）
     *
     * @param userId         当前用户ID
     * @param conversationId 会话ID（null则自动创建）
     * @param question       用户问题
     * @param kbIds          知识库范围过滤（null/空表示全库）
     * @param userProfile    用户补充画像
     * @return 会话ID
     */
    public Long executeAsync(Long userId, Long conversationId, String question, List<Long> kbIds,
                              String userProfile) {
        // 复用现有的 execute 方法，传入 null emitter（内部会跳过 SSE 发送）
        return execute(userId, conversationId, question, kbIds, userProfile, null);
    }

    /**
     * 完整 RAG 流水线（SSE 流式输出）
     *
     * @param userId         当前用户ID
     * @param conversationId 会话ID（null则自动创建）
     * @param question       用户问题
     * @param kbIds          知识库范围过滤（null/空表示全库）
     * @param userProfile    用户补充画像
     * @param emitter        SSE 发送器（可为 null，用于 MQ 异步模式）
     * @return 会话ID
     */
    public Long execute(Long userId, Long conversationId, String question, List<Long> kbIds,
                        String userProfile, SseEmitter emitter) {
        long startTime = System.currentTimeMillis();

        // ① 获取/创建会话
        Conversation conversation = getOrCreateConversation(userId, conversationId, question);

        // ② 先读取历史（在保存本条消息之前，避免把当前问题混入 history）
        String history = buildConversationHistory(conversation.getId());

        // ③ 保存用户消息
        saveMessage(conversation.getId(), "user", question, null, null);

        // ④ 归一化问题，自增频次
        String normalized = ragCacheService.normalize(question);
        RagCacheScope cacheScope = RagCacheScope.of(userId, kbIds);
        long frequency = ragCacheService.incrementFrequency(normalized);
        log.info("[RAG Cache] question freq={} normalized={}", frequency, normalized);

        // ⑤ 频次 >= 阈值时检查缓存（首次及低频时跳过，避免缓存穿透）
        if (frequency >= aiConfigHolder.getInt("cache.freq_threshold")) {
            RagCachedResult cached = ragCacheService.getCache(normalized, cacheScope);
            if (cached != null) {
                // 命中缓存 → 模拟流式输出后直接返回
                replayFromCache(conversation, cached, startTime, emitter);
                return conversation.getId();
            }
        }

        // ⑥ 未命中缓存 → 执行完整 RAG 流水线
        Map<String, Object> retrievalLog = new LinkedHashMap<>();
        retrievalLog.put("originalQuery", question);

        // 计算 Query Embedding（用于 Query Intent Cache）
        List<Float> queryEmbedding = null;
        try {
            queryEmbedding = vectorRetriever.embed(question);
        } catch (Exception e) {
            log.warn("[RAG Pipeline] Query Embedding 计算失败，跳过 Query Intent Cache: {}", e.getMessage());
        }

        // ===== Step 0: Query Intent Cache 检查 =====
        if (queryEmbedding != null) {
            QueryIntentResult intentResult = queryIntentCacheService.findCachedResult(question, queryEmbedding, cacheScope);
            if (intentResult != null) {
                replayFromIntentCache(conversation, intentResult, startTime, emitter);
                return conversation.getId();
            }
        }

        try {
            // ===== Step 1: 高风险情形检测 =====
            boolean isEmergency = safetyGuard.isEmergency(question);

            // ===== Step 2: Query 改写（带剪枝：简单查询跳过改写）=====
            String rewrittenQuery;
            boolean isSimpleQuery = queryComplexityAnalyzer.isSimpleQuery(question);
            if (isSimpleQuery) {
                log.info("[RAG Pipeline] 简单查询，跳过 Query Rewriter: {}", question);
                rewrittenQuery = question;
                retrievalLog.put("rewrittenQuery", rewrittenQuery);
                retrievalLog.put("skippedRewriter", true);
                sendSseEvent(emitter, "rewrite", Map.of("original", question, "rewritten", rewrittenQuery, "skipped", true));
            } else {
                rewrittenQuery = queryRewriter.rewrite(question);
                retrievalLog.put("rewrittenQuery", rewrittenQuery);
                sendSseEvent(emitter, "rewrite", Map.of("original", question, "rewritten", rewrittenQuery));
            }

            // ===== Step 3: 多路召回（带剪枝）=====
            long retrievalStart = System.currentTimeMillis();
            int vectorTopK = aiConfigHolder.getInt("rag.vector_top_k");
            int bm25TopK   = aiConfigHolder.getInt("rag.bm25_top_k");
            int rrfTopN    = aiConfigHolder.getInt("rag.rrf_top_n");
            int rerankTopK = aiConfigHolder.getInt("rag.rerank_top_k");

            // 知识库查询明确性判断（用于跳过联网搜索）
            boolean webSearchEnabled = aiConfigHolder.getBoolean("web_search.enabled", false);
            boolean isKbOnly = queryComplexityAnalyzer.isKnowledgeBaseOnly(kbIds, webSearchEnabled);
            if (isKbOnly) {
                log.info("[RAG Pipeline] 知识库查询明确，跳过联网搜索: kbIds={}", kbIds);
                retrievalLog.put("skippedWebSearch", true);
            }

            List<RetrievedChunk> vectorResults = vectorRetriever.retrieve(rewrittenQuery, null, kbIds, vectorTopK);
            List<RetrievedChunk> bm25Results;

            // 向量检索 Top-K 为空时跳过 BM25
            if (vectorResults.isEmpty()) {
                log.info("[RAG Pipeline] 向量检索 Top-K 为空，跳过 BM25，直接触发兜底");
                bm25Results = new ArrayList<>();
                retrievalLog.put("skippedBM25", true);
            } else {
                bm25Results = bm25Retriever.retrieve(rewrittenQuery, null, kbIds, bm25TopK);
            }

            // ===== Step 3.5: Graph RAG 检索（可选，默认关闭）=====
            List<RetrievedChunk> graphResults = Collections.emptyList();
            if (graphRagEnabled) {
                long graphStart = System.currentTimeMillis();
                graphResults = graphRagService.getGraphChunks(rewrittenQuery, kbIds);
                retrievalLog.put("graphResults", graphResults.size());
                retrievalLog.put("graphRagTime", System.currentTimeMillis() - graphStart);
                log.info("[RAG Pipeline] Graph RAG 检索完成: {} 条", graphResults.size());
            } else {
                retrievalLog.put("graphRagEnabled", false);
            }

            metricsService.record(MetricsService.RAG_RETRIEVAL_DURATION,
                    System.currentTimeMillis() - retrievalStart,
                    "mode", "rag_pipeline");
            retrievalLog.put("kbIds", kbIds != null ? kbIds : "all");
            retrievalLog.put("vectorResults", vectorResults.size());
            retrievalLog.put("bm25Results", bm25Results.size());
            sendSseEvent(emitter, "retrieval", Map.of(
                    "vectorCount", vectorResults.size(),
                    "bm25Count", bm25Results.size(),
                    "graphCount", graphResults.size()
            ));

            // ===== Step 4: RRF 融合（支持三路融合）=====
            List<RetrievedChunk> fusedResults;
            if (graphRagEnabled && !graphResults.isEmpty()) {
                fusedResults = rrfFusion.fuse(vectorResults, bm25Results, graphResults, rrfTopN);
            } else {
                fusedResults = rrfFusion.fuse(vectorResults, bm25Results, rrfTopN);
            }
            retrievalLog.put("rrfCount", fusedResults.size());

            // ===== Step 5: Cross-Encoder 重排序（带剪枝）=====
            List<RetrievedChunk> topChunks;
            if (fusedResults.isEmpty()) {
                topChunks = new ArrayList<>();
            } else {
                topChunks = reranker.rerank(rewrittenQuery, fusedResults, rerankTopK);
                // 重排序分数均 < 0.5 时，跳过上下文压缩，返回全部融合结果
                boolean allLowScore = !topChunks.isEmpty() && topChunks.stream()
                        .allMatch(c -> c.getRerankScore() < 0.5f);
                if (allLowScore) {
                    log.info("[RAG Pipeline] 重排序分数均 < 0.5，跳过上下文压缩，返回全部融合结果");
                    topChunks = fusedResults;
                    retrievalLog.put("skippedCompression", true);
                }
            }
            retrievalLog.put("rerankTop", topChunks.size());
            sendSseEvent(emitter, "rerank", Map.of("topK", topChunks.size()));

            // ===== Step 5.5: 批量补全文档名（knowledgeBaseId → sourceName）=====
            enrichSourceNames(topChunks);

            // ===== Step 6: 置信度评估 =====
            boolean needsFallback = safetyGuard.needsFallback(topChunks);
            // 向量检索与 BM25 均为空时，强制触发兜底
            if (vectorResults.isEmpty() && bm25Results.isEmpty()) {
                needsFallback = true;
                log.info("[RAG Pipeline] 向量检索与 BM25 均为空，强制触发兜底");
            }
            retrievalLog.put("isFallback", needsFallback);

            // ===== Step 7: 组装 Prompt =====
            String prompt = needsFallback
                    ? promptAssembler.assembleFallback(question, history)
                    : promptAssembler.assemble(question, topChunks, userProfile, history);

            // ===== Step 8: LLM 流式生成 =====
            final StringBuilder answerBuilder = new StringBuilder();
            final List<Map<String, Object>> sources = buildSources(topChunks);
            sendSseEvent(emitter, "start", Map.of("message", "开始生成..."));

            // Spring AI Reactor 流式生成（executor 线程中阻塞等待完成）
            try {
                final long[] firstTokenTime = { -1 };
                final long generationStart = System.currentTimeMillis();
                ChatModel model = aiConfigHolder.getChatModel();
                log.info("[RAG Pipeline] 使用 ChatModel: {}", model != null ? model.getClass().getName() : "null");
                model
                        .stream(new org.springframework.ai.chat.prompt.Prompt(prompt))
                        .doOnNext(chatResponse -> {
                            String token = chatResponse.getResult().getOutput().getText();
                            if (token != null && !token.isEmpty()) {
                                if (firstTokenTime[0] < 0) {
                                    firstTokenTime[0] = System.currentTimeMillis() - generationStart;
                                    metricsService.record(MetricsService.LLM_FIRST_TOKEN_LATENCY,
                                            firstTokenTime[0], "mode", "rag_pipeline");
                                }
                                answerBuilder.append(token);
                                sendSseEvent(emitter, "token", Map.of("content", token));
                            }
                        })
                        .blockLast();
                metricsService.record(MetricsService.LLM_GENERATION_DURATION,
                        System.currentTimeMillis() - generationStart, "mode", "rag_pipeline");

                String answer = answerBuilder.toString();
                if (isEmergency)   answer += safetyGuard.getEmergencyWarning();
                if (needsFallback) answer += safetyGuard.getFallbackNotice();

                // 答案句子级溯源
                List<Map<String, Object>> provenance = provenanceService.extractProvenance(answer, topChunks);

                int elapsed = (int) (System.currentTimeMillis() - startTime);
                saveMessage(conversation.getId(), "assistant", answer,
                        JSON.toJSONString(sources), JSON.toJSONString(provenance));

                // ===== LLM 成本追踪 =====
                try {
                    long inputTokens = prompt.length() / 2L;
                    long outputTokens = answer.length() / 2L;
                    String modelName = aiConfigHolder.getString("llm.model", "qwen-plus");
                    llmCostTrackingService.recordUsage(
                            userId,
                            conversation.getId().toString(),
                            conversation.getId(),
                            modelName,
                            inputTokens,
                            outputTokens,
                            elapsed,
                            needsFallback ? "FALLBACK" : "RAG"
                    );
                } catch (Exception costEx) {
                    log.warn("[RAG Pipeline] LLM 成本追踪记录失败，不影响主链路: {}", costEx.getMessage());
                }

                RagCachedResult cacheResult = new RagCachedResult(
                        answer, sources, needsFallback, isEmergency, rewrittenQuery, retrievalLog, provenance);
                ragCacheService.putCacheIfFrequent(normalized, cacheScope, cacheResult, frequency);

                // 保存到 Query Intent Cache
                if (queryEmbedding != null) {
                    QueryIntentResult intentResult = new QueryIntentResult(
                            topChunks.stream().map(RetrievedChunk::getId).filter(Objects::nonNull).collect(Collectors.toList()),
                            topChunks.stream().map(RetrievedChunk::getId).filter(Objects::nonNull).collect(Collectors.toList()),
                            answer,
                            sources,
                            provenance,
                            rewrittenQuery,
                            retrievalLog
                    );
                    queryIntentCacheService.cacheQueryResult(question, queryEmbedding, cacheScope, intentResult);
                }

                Map<String, Object> donePayload = new LinkedHashMap<>();
                donePayload.put("sources", sources);
                donePayload.put("provenance", provenance);
                donePayload.put("isFallback", needsFallback);
                donePayload.put("isEmergency", isEmergency);
                donePayload.put("responseTime", elapsed);
                donePayload.put("conversationId", conversation.getId());
                donePayload.put("retrievalLog", retrievalLog);
                sendSseEvent(emitter, "done", donePayload);
                if (emitter != null) {
                    if (emitter != null) {
                    emitter.complete();
                }
                }
                updateConversation(conversation);

            } catch (Exception streamError) {
                log.error("LLM 生成失败", streamError);
                sendSseEvent(emitter, "error", Map.of("message", "生成失败，请重试"));
                if (emitter != null) {
                    emitter.completeWithError(streamError);
                }
            }

        } catch (Exception e) {
            log.error("RAG Pipeline 执行失败", e);
            sendSseEvent(emitter, "error", Map.of("message", "系统异常：" + e.getMessage()));
            if (emitter != null) {
                emitter.completeWithError(e);
            }
        }

        return conversation.getId();
    }

    /**
     * 从缓存结果模拟流式输出，避免再次执行 RAG 流水线
     */
    private void replayFromCache(Conversation conversation, RagCachedResult cached,
                                  long startTime, SseEmitter emitter) {
        log.info("[RAG Cache] replaying cached answer for conversationId={}", conversation.getId());
        try {
            // 发送改写事件（来自缓存）
            sendSseEvent(emitter, "rewrite", Map.of(
                    "original", cached.getRetrievalLog().getOrDefault("originalQuery", ""),
                    "rewritten", cached.getRewrittenQuery() != null ? cached.getRewrittenQuery() : "",
                    "fromCache", true
            ));
            sendSseEvent(emitter, "start", Map.of("message", "开始生成（缓存）..."));

            // 分块发送 token，模拟流式效果
            String answer = cached.getAnswer();
            int len = answer.length();
            for (int i = 0; i < len; i += CACHE_CHUNK_SIZE) {
                String chunk = answer.substring(i, Math.min(i + CACHE_CHUNK_SIZE, len));
                sendSseEvent(emitter, "token", Map.of("content", chunk));
            }

            // 保存 AI 回答到数据库
            int elapsed = (int) (System.currentTimeMillis() - startTime);
            saveMessage(conversation.getId(), "assistant", answer,
                    JSON.toJSONString(cached.getSources()),
                    JSON.toJSONString(cached.getProvenance()));

            // 发送完成事件
            Map<String, Object> donePayload = new LinkedHashMap<>();
            donePayload.put("sources", cached.getSources());
            donePayload.put("provenance", cached.getProvenance());
            donePayload.put("isFallback", cached.isFallback());
            donePayload.put("isEmergency", cached.isEmergency());
            donePayload.put("responseTime", elapsed);
            donePayload.put("conversationId", conversation.getId());
            donePayload.put("retrievalLog", cached.getRetrievalLog());
            donePayload.put("fromCache", true);
            sendSseEvent(emitter, "done", donePayload);

            emitter.complete();
            updateConversation(conversation);
        } catch (Exception e) {
            log.error("缓存回放失败", e);
            if (emitter != null) {
                emitter.completeWithError(e);
            }
        }
    }

    /**
     * 从 Query Intent Cache 结果模拟流式输出
     */
    private void replayFromIntentCache(Conversation conversation, QueryIntentResult intentResult,
                                        long startTime, SseEmitter emitter) {
        log.info("[RAG Pipeline] Query Intent Cache 命中，直接回放: conversationId={}", conversation.getId());
        try {
            sendSseEvent(emitter, "rewrite", Map.of(
                    "original", intentResult.getRetrievalLog() != null ? intentResult.getRetrievalLog().getOrDefault("originalQuery", "") : "",
                    "rewritten", intentResult.getRewrittenQuery() != null ? intentResult.getRewrittenQuery() : "",
                    "fromIntentCache", true
            ));
            sendSseEvent(emitter, "start", Map.of("message", "开始生成（Query Intent 缓存）..."));

            // 分块发送 token，模拟流式效果
            String answer = intentResult.getAnswer();
            int len = answer.length();
            for (int i = 0; i < len; i += CACHE_CHUNK_SIZE) {
                String chunk = answer.substring(i, Math.min(i + CACHE_CHUNK_SIZE, len));
                sendSseEvent(emitter, "token", Map.of("content", chunk));
            }

            // 保存 AI 回答到数据库
            int elapsed = (int) (System.currentTimeMillis() - startTime);
            saveMessage(conversation.getId(), "assistant", answer,
                    JSON.toJSONString(intentResult.getSources()),
                    JSON.toJSONString(intentResult.getProvenance()));

            // 发送完成事件
            Map<String, Object> donePayload = new LinkedHashMap<>();
            donePayload.put("sources", intentResult.getSources());
            donePayload.put("provenance", intentResult.getProvenance());
            donePayload.put("isFallback", intentResult.getRetrievalLog() != null ? intentResult.getRetrievalLog().getOrDefault("isFallback", false) : false);
            donePayload.put("isEmergency", false);
            donePayload.put("responseTime", elapsed);
            donePayload.put("conversationId", conversation.getId());
            donePayload.put("retrievalLog", intentResult.getRetrievalLog());
            donePayload.put("fromIntentCache", true);
            sendSseEvent(emitter, "done", donePayload);

            emitter.complete();
            updateConversation(conversation);
        } catch (Exception e) {
            log.error("Query Intent Cache 回放失败", e);
            if (emitter != null) {
                emitter.completeWithError(e);
            }
        }
    }

    // ==================== 私有方法 ====================

    private Conversation getOrCreateConversation(Long userId, Long conversationId, String question) {
        if (conversationId != null) {
            Conversation existing = conversationMapper.selectById(conversationId);
            if (existing != null && existing.getUserId().equals(userId)) {
                return existing;
            }
        }
        // 创建新会话，标题取前20个字符
        Conversation conv = new Conversation();
        conv.setUserId(userId);
        conv.setTitle(question.length() > 20 ? question.substring(0, 20) + "..." : question);
        conv.setMessageCount(0);
        conv.setLastActive(LocalDateTime.now());
        conversationMapper.insert(conv);
        return conv;
    }

    private QaMessage saveMessage(Long conversationId, String role, String content,
                                  String sources, String provenance) {
        QaMessage qaMsg = new QaMessage();
        qaMsg.setConversationId(conversationId);
        qaMsg.setRole(role);
        qaMsg.setContent(content);
        qaMsg.setSources(sources);
        qaMsg.setProvenance(provenance);
        // agentTrace / mcpCalls / reflectionLog 由 CraftEngine 负责写入，此处为 null
        qaMsg.setAgentTrace(null);
        qaMsg.setMcpCalls(null);
        qaMsg.setReflectionLog(null);
        qaMsg.setIsFallback(0);
        qaMsg.setFeedback(0);
        qaMessageMapper.insert(qaMsg);
        return qaMsg;
    }

    private void updateConversation(Conversation conv) {
        Integer current = conv.getMessageCount();
        conv.setMessageCount(current == null ? 2 : current + 2);
        conv.setLastActive(LocalDateTime.now());
        conversationMapper.updateById(conv);
    }

    private String buildConversationHistory(Long conversationId) {
        // 取最近6条消息（3轮对话）作为上下文
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Message> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Message>()
                        .eq(Message::getConversationId, conversationId)
                        .orderByDesc(Message::getCreateTime)
                        .last("LIMIT 6");

        List<Message> messages = messageMapper.selectList(wrapper);
        if (messages.isEmpty()) return "";

        // 反转为正序
        Collections.reverse(messages);

        return messages.stream()
                .map(m -> ("user".equals(m.getRole()) ? "用户" : "助手") + "：" + m.getContent())
                .collect(Collectors.joining("\n"));
    }

    /**
     * 批量查询文档名，补全 chunk.sourceName
     */
    private void enrichSourceNames(List<RetrievedChunk> chunks) {
        Set<Long> kbIds = chunks.stream()
                .map(RetrievedChunk::getKnowledgeBaseId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (kbIds.isEmpty()) return;

        List<KnowledgeBase> kbList = knowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KnowledgeBase>()
                        .in(KnowledgeBase::getId, kbIds)
                        .select(KnowledgeBase::getId, KnowledgeBase::getName)
        );
        Map<Long, String> nameMap = kbList.stream()
                .collect(Collectors.toMap(KnowledgeBase::getId, KnowledgeBase::getName));

        chunks.forEach(chunk -> {
            if (chunk.getKnowledgeBaseId() != null) {
                chunk.setSourceName(nameMap.getOrDefault(chunk.getKnowledgeBaseId(), "知识库文档"));
            }
        });
    }

    private List<Map<String, Object>> buildSources(List<RetrievedChunk> chunks) {
        List<Map<String, Object>> sources = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk chunk = chunks.get(i);
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("index", i + 1);
            source.put("name", chunk.getSourceName() != null ? chunk.getSourceName() : "知识库文档");
            source.put("chapter", chunk.getChapter());
            source.put("pageNumber", chunk.getPageNumber());
            source.put("content", chunk.getContent().substring(0, Math.min(100, chunk.getContent().length())) + "...");
            source.put("score", chunk.getRerankScore());
            source.put("knowledgeBaseId", chunk.getKnowledgeBaseId());
            sources.add(source);
        }
        return sources;
    }

    private void sendSseEvent(SseEmitter emitter, String event, Object data) {
        if (emitter == null) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(JSON.toJSONString(data)));
        } catch (Exception e) {
            log.warn("SSE发送失败: {}", e.getMessage());
        }
    }
}

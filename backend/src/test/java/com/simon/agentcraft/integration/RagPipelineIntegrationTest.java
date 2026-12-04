package com.simon.agentcraft.integration;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.Conversation;
import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.entity.Message;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.ConversationMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.mapper.MessageMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.rag.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RAG 端到端集成测试。
 *
 * <p>使用 H2 内存库 + Mock LLM / Retriever，验证完整 RAG 链路：
 * Query 改写 → 多路召回 → RRF 融合 → 重排序 → Prompt 组装 → LLM 流式生成 → 保存消息。</p>
 */
@IntegrationTestBase
class RagPipelineIntegrationTest {

    @Autowired
    private RagPipeline ragPipeline;

    @MockitoBean
    private AiConfigHolder aiConfigHolder;

    @MockitoBean
    private QueryRewriter queryRewriter;

    @MockitoBean
    private QueryComplexityAnalyzer queryComplexityAnalyzer;

    @MockitoBean
    private VectorRetriever vectorRetriever;

    @MockitoBean
    private BM25Retriever bm25Retriever;

    @MockitoBean
    private RRFFusion rrfFusion;

    @MockitoBean
    private CrossEncoderReranker reranker;

    @MockitoBean
    private PromptAssembler promptAssembler;

    @MockitoBean
    private SafetyGuard safetyGuard;

    @MockitoBean
    private RagCacheService ragCacheService;

    @MockitoBean
    private ConversationMapper conversationMapper;

    @MockitoBean
    private MessageMapper messageMapper;

    @MockitoBean
    private QaMessageMapper qaMessageMapper;

    @MockitoBean
    private KnowledgeBaseMapper knowledgeBaseMapper;

    @MockitoBean
    private MetricsService metricsService;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void setUp() {
        when(aiConfigHolder.getInt("cache.freq_threshold")).thenReturn(10);
        when(aiConfigHolder.getInt("rag.vector_top_k")).thenReturn(20);
        when(aiConfigHolder.getInt("rag.bm25_top_k")).thenReturn(20);
        when(aiConfigHolder.getInt("rag.rrf_top_n")).thenReturn(25);
        when(aiConfigHolder.getInt("rag.rerank_top_k")).thenReturn(5);
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);

        when(queryRewriter.rewrite(anyString())).thenReturn("改写后的问题");
        when(queryComplexityAnalyzer.isSimpleQuery(anyString())).thenReturn(false);
        when(safetyGuard.isEmergency(anyString())).thenReturn(false);
        when(safetyGuard.needsFallback(anyList())).thenReturn(false);
        when(promptAssembler.assemble(anyString(), anyList(), any(), anyString())).thenReturn("组装后的 prompt");
        when(ragCacheService.normalize(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(ragCacheService.incrementFrequency(anyString())).thenReturn(1L);

        RetrievedChunk chunk = new RetrievedChunk();
        chunk.setContent("测试内容");
        chunk.setSourceName("test.pdf");
        chunk.setScore(0.95f);

        when(vectorRetriever.retrieve(anyString(), any(), any(), anyInt())).thenReturn(List.of(chunk));
        when(bm25Retriever.retrieve(anyString(), any(), any(), anyInt())).thenReturn(List.of(chunk));
        when(rrfFusion.fuse(anyList(), anyList(), anyInt())).thenReturn(List.of(chunk));
        when(reranker.rerank(anyString(), anyList(), anyInt())).thenReturn(List.of(chunk));

        Conversation conversation = new Conversation();
        conversation.setId(1L);
        conversation.setUserId(1L);
        conversation.setMessageCount(0);
        when(conversationMapper.selectById(any())).thenReturn(conversation);
        when(conversationMapper.insert(any(Conversation.class))).thenAnswer(inv -> {
            Conversation c = inv.getArgument(0);
            c.setId(1L);
            return 1;
        });
        when(knowledgeBaseMapper.selectById(any())).thenReturn(new KnowledgeBase());

        // Mock LLM 流式返回两个 token
        AssistantMessage msg1 = new AssistantMessage("Hello ");
        AssistantMessage msg2 = new AssistantMessage("RAG");
        Generation gen1 = new Generation(msg1, null);
        Generation gen2 = new Generation(msg2, null);
        ChatResponse resp1 = new ChatResponse(List.of(gen1));
        ChatResponse resp2 = new ChatResponse(List.of(gen2));

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(resp1, resp2));
    }

    @Test
    void shouldRunFullRagPipeline() throws Exception {
        SseEmitter emitter = spy(new SseEmitter(30_000L));

        Long conversationId = ragPipeline.execute(1L, null, "什么是 RAG？", null, "", emitter);

        assertThat(conversationId).isEqualTo(1L);

        // 验证 SSE 正常完成（测试环境中 emitter 无实际 HTTP handler，无法触发 onCompletion callback，
        // 因此通过 verify complete() 调用来断言流程结束）
        verify(emitter).complete();

        // 验证链路各组件被调用
        verify(queryRewriter).rewrite("什么是 RAG？");
        verify(vectorRetriever).retrieve(anyString(), any(), any(), anyInt());
        verify(bm25Retriever).retrieve(anyString(), any(), any(), anyInt());
        verify(rrfFusion).fuse(anyList(), anyList(), anyInt());
        verify(reranker).rerank(anyString(), anyList(), anyInt());
        verify(promptAssembler).assemble(anyString(), anyList(), any(), anyString());
        verify(chatModel).stream(any(Prompt.class));
        verify(qaMessageMapper, atLeastOnce()).insert(any(QaMessage.class));
    }

    @Test
    void shouldAssembleFallbackPromptWhenLowConfidence() throws Exception {
        when(safetyGuard.needsFallback(anyList())).thenReturn(true);
        when(promptAssembler.assembleFallback(anyString(), anyString())).thenReturn("fallback prompt");

        SseEmitter emitter = spy(new SseEmitter(30_000L));

        ragPipeline.execute(1L, null, "测试问题", null, "", emitter);

        verify(emitter).complete();
        verify(promptAssembler).assembleFallback(anyString(), anyString());
        verify(promptAssembler, never()).assemble(anyString(), anyList(), any(), anyString());
    }
}

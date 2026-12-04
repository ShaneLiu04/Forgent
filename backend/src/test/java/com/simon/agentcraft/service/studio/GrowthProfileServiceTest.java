package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.SemanticMemory;
import com.simon.agentcraft.entity.vo.studio.GrowthProfileVO;
import com.simon.agentcraft.mapper.*;
import com.simon.agentcraft.memory.SemanticMemoryService;
import com.simon.agentcraft.service.rag.ChineseTextTokenizer;
import com.simon.agentcraft.support.MybatisPlusTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GrowthProfileServiceTest {

    private QaConversationMapper conversationMapper;
    private QaMessageMapper messageMapper;
    private CraftMapper craftMapper;
    private SemanticMemoryService semanticMemoryService;
    private GrowthProfileService service;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(QaConversation.class, QaMessage.class, Craft.class,
                com.simon.agentcraft.entity.studio.Note.class, com.simon.agentcraft.entity.studio.Skill.class);
    }

    @BeforeEach
    void setUp() {
        conversationMapper = mock(QaConversationMapper.class);
        messageMapper = mock(QaMessageMapper.class);
        craftMapper = mock(CraftMapper.class);
        semanticMemoryService = mock(SemanticMemoryService.class);
        service = new GrowthProfileService(conversationMapper, messageMapper, craftMapper,
                mock(NoteMapper.class), mock(GeneratedOutputMapper.class), mock(CustomAgentMapper.class),
                mock(SkillMapper.class), mock(KnowledgeBaseMapper.class), new ChineseTextTokenizer(),
                semanticMemoryService, mock(StudioAiSupport.class));
    }

    private static QaMessage msg(long id, long conv, String role, String content, LocalDateTime time) {
        QaMessage m = new QaMessage();
        m.setId(id);
        m.setConversationId(conv);
        m.setRole(role);
        m.setContent(content);
        m.setCreateTime(time);
        return m;
    }

    @Test
    void gapsPairEachBadAnswerWithThePrecedingQuestion() {
        LocalDateTime t = LocalDateTime.now().minusHours(3);
        List<QaMessage> questions = List.of(
                msg(1, 10, "user", "合同违约金怎么算", t),
                msg(3, 10, "user", "年假几天", t.plusMinutes(10)));
        QaMessage fallback = msg(2, 10, "assistant", null, t.plusMinutes(1));
        fallback.setIsFallback(1);
        QaMessage disliked = msg(4, 10, "assistant", null, t.plusMinutes(11));
        disliked.setFeedback(-1);
        QaMessage fine = msg(6, 10, "assistant", null, t.plusMinutes(20));
        fine.setFeedback(1);

        List<GrowthProfileVO.Gap> gaps = GrowthProfileService.gaps(questions, List.of(fallback, disliked, fine));

        assertThat(gaps).extracting(GrowthProfileVO.Gap::getQuestion).containsExactly("年假几天", "合同违约金怎么算");
        assertThat(gaps).extracting(GrowthProfileVO.Gap::getReason).containsExactly("disliked", "fallback");
    }

    @Test
    void formatPreferencesCountQuestionsPerFormat() {
        List<GrowthProfileVO.WeightedItem> items = GrowthProfileService.formatPreferences(List.of(
                "用表格对比 Milvus 和 ES", "给我 SQL 代码", "整理成表格", "随便聊聊"));

        assertThat(items.get(0).getName()).isEqualTo("表格");
        assertThat(items.get(0).getCount()).isEqualTo(2);
        assertThat(items).extracting(GrowthProfileVO.WeightedItem::getName).contains("代码", "对比分析");
    }

    @Test
    @SuppressWarnings("unchecked")
    void profileAggregatesActivityTopicsAndQuality() {
        LocalDateTime now = LocalDateTime.now();
        QaConversation conv = new QaConversation();
        conv.setId(10L);
        conv.setLastActive(now);
        conv.setKbIds("[1]");
        when(conversationMapper.selectList(any())).thenReturn(List.of(conv));
        QaMessage like = msg(2, 10, "assistant", null, now.minusMinutes(1));
        like.setFeedback(1);
        when(messageMapper.selectList(any())).thenReturn(
                List.of(msg(1, 10, "user", "向量检索的召回率怎么提升", now.minusMinutes(2)),
                        msg(3, 10, "user", "向量检索和 BM25 怎么融合", now.minusDays(1))),
                List.of(like));
        Craft craft = new Craft();
        craft.setStatus("COMPLETED");
        craft.setUserRating(4);
        craft.setGoal("调研向量检索方案");
        craft.setCreateTime(now.minusDays(2));
        when(craftMapper.selectList(any())).thenReturn(List.of(craft));

        GrowthProfileVO p = service.profile(7L, 30);

        assertThat(p.getActivity()).hasSize(30);
        assertThat(p.getTotals().getQuestions()).isEqualTo(2);
        assertThat(p.getTotals().getCraftsCompleted()).isEqualTo(1);
        assertThat(p.getActiveDays()).isEqualTo(3);
        assertThat(p.getCurrentStreak()).isEqualTo(3);
        assertThat(p.getTopics().get(0).getName()).isEqualTo("向量");
        assertThat(p.getQuality().getSatisfaction()).isEqualTo(1.0);
        assertThat(p.getQuality().getAvgCraftRating()).isEqualTo(4.0);
    }

    @Test
    void syncMemoryArchivesOldProfileAndStoresNewOne() {
        GrowthProfileService spy = spy(service);
        GrowthProfileVO p = new GrowthProfileVO();
        p.setDays(30);
        p.getTotals().setQuestions(3);
        p.setTopics(List.of(new GrowthProfileVO.WeightedItem("向量检索", 3)));
        doReturn(p).when(spy).profile(7L, 30);
        SemanticMemory old = new SemanticMemory();
        old.setMemoryId("m-old");
        when(semanticMemoryService.recallByUser(7L, GrowthProfileService.MEMORY_CATEGORY, 20)).thenReturn(List.of(old));
        SemanticMemory stored = new SemanticMemory();
        stored.setMemoryId("m-new");
        when(semanticMemoryService.storeFact(eq(7L), isNull(), eq("user_profile"), anyString(), eq("growth_profile"), anyDouble()))
                .thenReturn(stored);

        Map<String, Object> result = spy.syncMemory(7L, 30);

        verify(semanticMemoryService).archive("m-old");
        assertThat(result).containsEntry("memoryId", "m-new");
        assertThat((String) result.get("content")).contains("向量检索");
    }

    @Test
    void insightRequiresSomeActivity() {
        when(conversationMapper.selectList(any())).thenReturn(List.of());
        when(craftMapper.selectList(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.insight(7L, 30)).isInstanceOf(BusinessException.class);
    }
}

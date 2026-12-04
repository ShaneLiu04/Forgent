package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.entity.EpisodicMemory;
import com.simon.agentcraft.mapper.EpisodicMemoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EpisodicMemoryServiceTest {

    @Mock
    private EpisodicMemoryMapper episodicMemoryMapper;

    private EpisodicMemoryService service;

    @BeforeEach
    void setUp() {
        service = new EpisodicMemoryService(episodicMemoryMapper);
    }

    @Test
    void shouldSaveStepEpisode() {
        CraftTask.Step step = new CraftTask.Step();
        step.setId("s1");
        step.setName("收集资料");
        step.setDescription("搜索相关知识库与网络资料");
        step.setTools(List.of("web_search", "knowledge_base"));

        ArgumentCaptor<EpisodicMemory> captor = ArgumentCaptor.forClass(EpisodicMemory.class);
        service.saveEpisode(1L, "craft-001", "RESEARCH", step, "找到 5 篇相关资料", true, 0.85);

        verify(episodicMemoryMapper).insert(captor.capture());
        EpisodicMemory saved = captor.getValue();
        assertNotNull(saved.getEpisodeId());
        assertTrue(saved.getEpisodeId().startsWith("ep_"));
        assertEquals(1L, saved.getUserId());
        assertEquals("craft-001", saved.getCraftId());
        assertEquals("RESEARCH", saved.getTaskType());
        assertEquals("s1", saved.getStepId());
        assertEquals("收集资料", saved.getStepName());
        assertEquals(1, saved.getSuccess());
        assertEquals("web_search,knowledge_base", saved.getToolsUsed());
    }

    @Test
    void shouldSaveCraftLevelEpisode() {
        ArgumentCaptor<EpisodicMemory> captor = ArgumentCaptor.forClass(EpisodicMemory.class);
        service.saveEpisode(1L, "craft-002", "REPORT", "生成行业报告",
                "已完成资料收集", "报告已生成", true, 0.9);

        verify(episodicMemoryMapper).insert(captor.capture());
        EpisodicMemory saved = captor.getValue();
        assertEquals("生成行业报告", saved.getGoal());
        assertEquals("已完成资料收集", saved.getContextSummary());
        assertEquals("报告已生成", saved.getResultSummary());
    }

    @Test
    void shouldRecallByGoalWithQualityBoost() {
        EpisodicMemory e1 = episode(1L, "RESEARCH", "收集 AI 论文资料", "找到 10 篇论文", true, 0.9);
        EpisodicMemory e2 = episode(1L, "RESEARCH", "收集业务数据", "找到销售报表", true, 0.6);
        EpisodicMemory e3 = episode(1L, "RESEARCH", "无关经历", "做了其他事情", false, 0.5);
        when(episodicMemoryMapper.recallByUserAndTaskType(1L, "RESEARCH", 15))
                .thenReturn(List.of(e1, e2, e3));

        List<EpisodicMemory> result = service.recallByGoal(1L, "RESEARCH", "AI 论文", 5);

        assertEquals(1, result.size());
        assertEquals("收集 AI 论文资料", result.get(0).getContextSummary());
    }

    @Test
    void shouldTouchRecalledCount() {
        EpisodicMemory e = episode(1L, "RESEARCH", "ctx", "result", true, 0.8);
        e.setEpisodeId("ep_abc");
        service.touchRecalled(e);
        verify(episodicMemoryMapper).incrementRecalledCount("ep_abc");
    }

    private EpisodicMemory episode(Long userId, String taskType, String context, String result,
                                   boolean success, double quality) {
        EpisodicMemory e = new EpisodicMemory();
        e.setUserId(userId);
        e.setTaskType(taskType);
        e.setContextSummary(context);
        e.setResultSummary(result);
        e.setSuccess(success ? 1 : 0);
        e.setQualityScore(java.math.BigDecimal.valueOf(quality));
        return e;
    }
}

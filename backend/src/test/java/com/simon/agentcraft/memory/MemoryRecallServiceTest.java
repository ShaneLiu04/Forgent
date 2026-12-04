package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.entity.SemanticMemory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemoryRecallServiceTest {

    @Mock
    private SharedMemoryBus sharedMemoryBus;

    @Mock
    private SemanticMemoryService semanticMemoryService;

    @Mock
    private EpisodicMemoryService episodicMemoryService;

    private MemoryRecallService service;

    @BeforeEach
    void setUp() {
        service = new MemoryRecallService(sharedMemoryBus, semanticMemoryService, episodicMemoryService);
    }

    @Test
    void shouldRecallGlobalProceduralMemory() {
        when(sharedMemoryBus.readGlobalProceduralMemory())
                .thenReturn(Map.of("procedural_RESEARCH_default",
                        "生成研究报告时应先收集资料再分析"));

        CraftTask.Step step = new CraftTask.Step();
        step.setId("s1");
        step.setName("资料收集");
        step.setDescription("收集 AI 行业资料");

        List<String> memories = service.recall("craft-001", null, "RESEARCH",
                "生成 AI 行业研究报告", step, Collections.emptyList(), 5);

        assertEquals(1, memories.size());
        assertTrue(memories.get(0).contains("生成研究报告"));
    }

    @Test
    void shouldMergeSemanticAndWorkingMemory() {
        SemanticMemory semantic = new SemanticMemory();
        semantic.setMemoryId("sm_1");
        semantic.setContent("用户偏好中文回答");
        semantic.setWeight(BigDecimal.ONE);

        when(semanticMemoryService.recallByUser(1L, null, 15)).thenReturn(List.of(semantic));
        when(episodicMemoryService.recallByUser(any(), any(), anyInt())).thenReturn(Collections.emptyList());
        when(sharedMemoryBus.readGlobalProceduralMemory()).thenReturn(Collections.emptyMap());
        when(sharedMemoryBus.readAll("craft-001", SharedMemoryBus.MemoryScope.WORKING))
                .thenReturn(Map.of("step_result_s0", "前置步骤输出：用中文总结当前进展"));

        List<String> memories = service.recall("craft-001", 1L, null,
                "用中文总结", null, Collections.emptyList(), 5);

        assertEquals(2, memories.size());
        assertTrue(memories.contains("用户偏好中文回答"));
        assertTrue(memories.stream().anyMatch(m -> m.contains("前置步骤输出")));
    }

    @Test
    void shouldStoreSemanticFact() {
        SemanticMemory expected = new SemanticMemory();
        expected.setMemoryId("sm_test");
        when(semanticMemoryService.storeFact(1L, "craft-001", "fact",
                "任务目标: 生成报告；结果: 完成", "craft_result", 0.8)).thenReturn(expected);

        SemanticMemory result = service.storeSemanticFact(1L, "craft-001", "fact",
                "任务目标: 生成报告；结果: 完成", "craft_result", 0.8);

        assertEquals("sm_test", result.getMemoryId());
    }

    @Test
    void shouldReturnEmptyWhenNoTermsAndNoMemories() {
        List<String> memories = service.recall("craft-001", null, null,
                "", null, Collections.emptyList(), 5);

        assertTrue(memories.isEmpty());
    }
}

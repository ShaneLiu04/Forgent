package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.SemanticMemory;
import com.simon.agentcraft.mapper.SemanticMemoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SemanticMemoryServiceTest {

    @Mock
    private SemanticMemoryMapper semanticMemoryMapper;

    private SemanticMemoryService service;
    private final List<SemanticMemory> captured = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new SemanticMemoryService(semanticMemoryMapper);
        captured.clear();
        lenient().doAnswer(invocation -> {
            captured.add(invocation.getArgument(0));
            return 1;
        }).when(semanticMemoryMapper).insert(any(SemanticMemory.class));
    }

    @Test
    void shouldStoreFactAndGenerateMemoryId() {
        SemanticMemory result = service.storeFact(1L, "craft-001", "preference",
                "用户喜欢简洁回答", "user_explicit", 0.9);

        verify(semanticMemoryMapper, times(1)).insert(any(SemanticMemory.class));
        assertEquals(1, captured.size());
        SemanticMemory saved = captured.get(0);
        assertNotNull(saved.getMemoryId());
        assertTrue(saved.getMemoryId().startsWith("sm_"));
        assertEquals(1L, saved.getUserId());
        assertEquals("preference", saved.getCategory());
        assertEquals("ACTIVE", saved.getStatus());
        assertEquals(saved.getMemoryId(), result.getMemoryId());
    }

    @Test
    void shouldSkipEmptyContent() {
        SemanticMemory result = service.storeFact(1L, "craft-001", "fact", "   ", "extraction", 1.0);
        assertNull(result);
        verify(semanticMemoryMapper, never()).insert(any(SemanticMemory.class));
    }

    @Test
    void shouldClampWeightToRange() {
        service.storeFact(1L, "craft-001", "fact", "content", "extraction", 2.0);
        service.storeFact(1L, "craft-001", "fact", "content", "extraction", -0.5);

        verify(semanticMemoryMapper, times(2)).insert(any(SemanticMemory.class));
        assertEquals(1.0, captured.get(0).getWeight().doubleValue());
        assertEquals(0.0, captured.get(1).getWeight().doubleValue());
    }

    @Test
    void shouldRecallByGoalWithKeywordMatch() {
        SemanticMemory m1 = memory(1L, "用户偏好使用 Markdown 格式");
        SemanticMemory m2 = memory(1L, "业务规则：退款需要审批");
        SemanticMemory m3 = memory(1L, "无关的其他事实");
        when(semanticMemoryMapper.recallByUserAndCategory(1L, null, 15))
                .thenReturn(List.of(m1, m2, m3));

        List<SemanticMemory> result = service.recallByGoal(1L, "Markdown 格式", 5);

        assertEquals(1, result.size());
        assertEquals("用户偏好使用 Markdown 格式", result.get(0).getContent());
    }

    @Test
    void shouldDefaultCategoryAndSourceType() {
        service.storeFact(1L, "craft-001", null, "content", null, 1.0);

        verify(semanticMemoryMapper).insert(any(SemanticMemory.class));
        assertEquals("fact", captured.get(0).getCategory());
        assertEquals("extraction", captured.get(0).getSourceType());
    }

    private SemanticMemory memory(Long userId, String content) {
        SemanticMemory m = new SemanticMemory();
        m.setUserId(userId);
        m.setContent(content);
        m.setWeight(java.math.BigDecimal.ONE);
        m.setStatus("ACTIVE");
        return m;
    }
}

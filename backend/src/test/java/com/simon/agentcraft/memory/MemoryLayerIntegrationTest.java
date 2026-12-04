package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.EpisodicMemory;
import com.simon.agentcraft.entity.SemanticMemory;
import com.simon.agentcraft.integration.IntegrationTestBase;
import com.simon.agentcraft.mapper.EpisodicMemoryMapper;
import com.simon.agentcraft.mapper.SemanticMemoryMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;


import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 四级记忆层集成测试。
 *
 * <p>验证 semantic_memory / episodic_memory 表在 H2 中的 CRUD 与召回逻辑。</p>
 */
@IntegrationTestBase
class MemoryLayerIntegrationTest {

    @Autowired
    private SemanticMemoryMapper semanticMemoryMapper;

    @Autowired
    private EpisodicMemoryMapper episodicMemoryMapper;

    @Autowired
    private SemanticMemoryService semanticMemoryService;

    @Autowired
    private EpisodicMemoryService episodicMemoryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void tablesShouldExist() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME IN ('SEMANTIC_MEMORY', 'EPISODIC_MEMORY')",
                Integer.class);
        assertEquals(2, count);
    }

    @Test
    void semanticMemoryShouldPersistAndRecall() {
        semanticMemoryService.storeFact(100L, "craft-it-001", "preference",
                "集成测试用户偏好 Markdown", "user_explicit", 0.95);
        semanticMemoryService.storeFact(100L, "craft-it-001", "constraint",
                "回答必须包含来源引用", "extraction", 0.8);
        semanticMemoryService.storeFact(101L, "craft-it-001", "preference",
                "其他用户偏好", "user_explicit", 0.9);

        List<SemanticMemory> result = semanticMemoryService.recallByGoal(100L, "Markdown 偏好", 10);

        assertEquals(1, result.size());
        assertTrue(result.get(0).getContent().contains("Markdown"));
    }

    @Test
    void episodicMemoryShouldPersistAndRecall() {
        episodicMemoryService.saveEpisode(200L, "craft-it-002", "RESEARCH",
                "集成测试目标", "收集 AI 资料", "找到 3 篇论文", true, 0.88);
        episodicMemoryService.saveEpisode(200L, "craft-it-002", "RESEARCH",
                "另一个目标", "收集业务数据", "找到报表", true, 0.6);
        episodicMemoryService.saveEpisode(201L, "craft-it-003", "REPORT",
                "其他用户目标", "编写报告", "完成", true, 0.9);

        List<EpisodicMemory> result = episodicMemoryService.recallByGoal(200L, "RESEARCH", "AI 资料", 10);

        assertEquals(1, result.size());
        assertTrue(result.get(0).getContextSummary().contains("AI 资料")
                || result.get(0).getResultSummary().contains("论文"));
    }

    @Test
    void semanticMemoryShouldRespectUserIsolation() {
        semanticMemoryService.storeFact(300L, "craft-it-004", "fact", "事实：用户300的偏好", "extraction", 1.0);
        semanticMemoryService.storeFact(301L, "craft-it-004", "fact", "事实：用户301的偏好", "extraction", 1.0);

        List<SemanticMemory> result = semanticMemoryService.recallByGoal(300L, "用户300", 10);

        assertEquals(1, result.size());
        assertEquals("事实：用户300的偏好", result.get(0).getContent());
    }

    @Test
    void episodicMemoryShouldUpdateRecalledCount() {
        EpisodicMemory episode = episodicMemoryService.saveEpisode(400L, "craft-it-005", "GENERIC",
                "目标", "上下文", "结果", true, 0.8);

        int updated = episodicMemoryMapper.incrementRecalledCount(episode.getEpisodeId());
        assertEquals(1, updated);

        EpisodicMemory loaded = episodicMemoryMapper.selectById(episode.getId());
        assertEquals(1, loaded.getRecalledCount());
        assertNotNull(loaded.getLastRecalledAt());
    }
}

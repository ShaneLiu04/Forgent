package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.entity.McpToolRegistry;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.integration.IntegrationTestBase;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.mapper.McpToolRegistryMapper;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.service.StatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * StatsServiceImpl 集成测试
 * <p>使用 H2 内存库写入真实数据，验证统计聚合逻辑。</p>
 */
@IntegrationTestBase
class StatsServiceImplTest {

    @Autowired
    private StatsService statsService;

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private QaConversationMapper conversationMapper;

    @Autowired
    private QaMessageMapper messageMapper;

    @Autowired
    private KbKnowledgeBaseMapper kbKnowledgeBaseMapper;

    @Autowired
    private McpToolRegistryMapper toolRegistryMapper;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate = new JdbcTemplate(dataSource);
        cleanTables();
        seedData();
    }

    private void cleanTables() {
        jdbcTemplate.update("DELETE FROM qa_message");
        jdbcTemplate.update("DELETE FROM qa_conversation");
        jdbcTemplate.update("DELETE FROM sys_user");
        jdbcTemplate.update("DELETE FROM kb_knowledge_base");
        jdbcTemplate.update("DELETE FROM mcp_tool_registry");
    }

    private void seedData() {
        SysUser user = new SysUser();
        user.setUsername("stats-test-user");
        user.setPassword("pass");
        user.setRole("user");
        user.setStatus(1);
        user.setDeleted(0);
        userMapper.insert(user);

        QaConversation conversation = new QaConversation();
        conversation.setUserId(user.getId());
        conversation.setTitle("测试会话");
        conversation.setMessageCount(0);
        conversation.setDeleted(0);
        conversationMapper.insert(conversation);

        QaMessage userMsg = new QaMessage();
        userMsg.setConversationId(conversation.getId());
        userMsg.setRole("user");
        userMsg.setContent("如何配置权限系统");
        userMsg.setCreateTime(LocalDateTime.now());
        messageMapper.insert(userMsg);

        // 用于环比计算的上一个周期数据
        QaMessage previousUserMsg = new QaMessage();
        previousUserMsg.setConversationId(conversation.getId());
        previousUserMsg.setRole("user");
        previousUserMsg.setContent("之前的用户问题");
        previousUserMsg.setCreateTime(LocalDateTime.now().minusDays(8));
        messageMapper.insert(previousUserMsg);

        QaMessage assistantMsg = new QaMessage();
        assistantMsg.setConversationId(conversation.getId());
        assistantMsg.setRole("assistant");
        assistantMsg.setContent("权限系统配置说明");
        assistantMsg.setIsFallback(0);
        assistantMsg.setFeedback(1);
        assistantMsg.setResponseTime(120);
        assistantMsg.setSources("[{\"kbId\": 1, \"name\": \"产品手册\"}]");
        assistantMsg.setCreateTime(LocalDateTime.now());
        messageMapper.insert(assistantMsg);

        KbKnowledgeBase kb = new KbKnowledgeBase();
        kb.setName("产品手册");
        kb.setCategory("product");
        kb.setStatus("ready");
        kb.setUserId(user.getId());
        kb.setDeleted(0);
        kbKnowledgeBaseMapper.insert(kb);
        Long kbId = kb.getId();

        // 更新 assistant 消息的 sources，使其指向真实插入的知识库 ID
        QaMessage updateMsg = new QaMessage();
        updateMsg.setId(assistantMsg.getId());
        updateMsg.setSources("[{\"kbId\": " + kbId + ", \"name\": \"产品手册\"}]");
        messageMapper.updateById(updateMsg);

        McpToolRegistry tool = new McpToolRegistry();
        tool.setName("doc_search");
        tool.setDescription("文档检索");
        tool.setCallCount(100L);
        tool.setStatus("active");
        toolRegistryMapper.insert(tool);
    }

    @Test
    void getDashboardReturnsExpectedKeys() {
        Map<String, Object> dashboard = statsService.getDashboard("week");

        assertThat(dashboard).containsKeys(
                "totalUsers", "totalConversations", "totalMessages", "totalKnowledge",
                "periodMessages", "trends", "dailyTrend", "toolDistribution", "hotKb", "hotKeywords",
                "categoryDistribution", "fallbackStats", "feedbackStats");
        assertThat(dashboard.get("totalUsers")).isEqualTo(1L);
        assertThat(dashboard.get("totalConversations")).isEqualTo(1L);
        // 种子数据：当前周期与上一周期各 1 条用户消息
        assertThat(dashboard.get("totalMessages")).isEqualTo(2L);

        @SuppressWarnings("unchecked")
        Map<String, Integer> trends = (Map<String, Integer>) dashboard.get("trends");
        assertThat(trends).containsKeys("totalMessages", "totalKnowledge", "totalUsers", "periodMessages");
        // 当前周期 1 条用户消息，上一周期 1 条，环比为 0%
        assertThat(trends.get("periodMessages")).isEqualTo(0);
        assertThat(trends.get("totalMessages")).isEqualTo(0);
    }

    @Test
    void getTrendFillsMissingDays() {
        List<Map<String, Object>> trend = statsService.getTrend(7);

        assertThat(trend).hasSize(7);
        long nonZeroCount = trend.stream()
                .filter(e -> ((Long) e.get("count")) > 0)
                .count();
        assertThat(nonZeroCount).isEqualTo(1L);
    }

    @Test
    void getToolDistributionCalculatesPercentage() {
        List<Map<String, Object>> distribution = statsService.getToolDistribution();

        assertThat(distribution).hasSize(1);
        assertThat(distribution.get(0).get("name")).isEqualTo("doc_search");
        assertThat(distribution.get(0).get("value")).isEqualTo(100L);
        assertThat(distribution.get(0).get("percentage")).isEqualTo(100.0);
    }

    @Test
    void getHotKbAggregatesFromSources() {
        List<Map<String, Object>> hotKb = statsService.getHotKb();

        assertThat(hotKb).hasSize(1);
        assertThat(hotKb.get(0).get("kbName")).isEqualTo("产品手册");
        assertThat(hotKb.get(0).get("queryCount")).isEqualTo(1L);
    }

    @Test
    void getResponseTimeStatsCalculatesCorrectly() {
        Map<String, Object> stats = statsService.getResponseTimeStats();

        assertThat(stats.get("avgResponseTimeMs")).isEqualTo(120L);
        assertThat(stats.get("minResponseTimeMs")).isEqualTo(120);
        assertThat(stats.get("maxResponseTimeMs")).isEqualTo(120);
        assertThat(stats.get("sampleCount")).isEqualTo(1L);
    }
}

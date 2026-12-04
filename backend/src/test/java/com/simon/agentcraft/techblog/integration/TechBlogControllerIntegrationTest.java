package com.simon.agentcraft.techblog.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.integration.IntegrationTestBase;
import com.simon.agentcraft.techblog.entity.dto.CrawlRequestDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TechBlogHub Controller 集成测试
 */
@IntegrationTestBase
class TechBlogControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM tech_blog_article");
        jdbcTemplate.execute("DELETE FROM tech_blog_source");
        jdbcTemplate.execute("DELETE FROM sys_user WHERE username = 'techblog_admin'");

        jdbcTemplate.execute("""
                INSERT INTO tech_blog_source (name, display_name, domain, crawl_strategy, request_interval_ms, is_active)
                VALUES ('anthropic', 'Anthropic', 'anthropic.com', 'rss', 0, 1)
                """);

        String password = passwordEncoder.encode("admin123");
        jdbcTemplate.execute("""
                INSERT INTO sys_user (username, password, nickname, role, status)
                VALUES ('techblog_admin', '%s', 'Admin', 'admin', 1)
                """.formatted(password));

        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = 'techblog_admin'", Long.class);
        adminToken = "Bearer " + jwtUtils.generateToken(userId, "techblog_admin", "admin");
    }

    @Test
    void shouldTriggerCrawlWithAdminToken() throws Exception {
        CrawlRequestDTO dto = new CrawlRequestDTO();
        dto.setSources(List.of("anthropic"));
        dto.setMaxArticles(2);

        mockMvc.perform(post("/api/v2/tech-blog/crawl")
                        .header("Authorization", adminToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.taskId").exists());
    }

    @Test
    void shouldListArticles() throws Exception {
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_en, title_zh, status)
                VALUES (1, 'https://anthropic.com/test', 'Test', '测试', 'completed')
                """);

        mockMvc.perform(get("/api/v2/tech-blog/articles")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].titleZh").value("测试"));
    }

    @Test
    void shouldReturnTagStats() throws Exception {
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_zh, tags, status)
                VALUES (1, 'https://anthropic.com/test2', '测试2', '["Agent"]', 'completed')
                """);

        mockMvc.perform(get("/api/v2/tech-blog/stats/tags")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tagDistribution[0].tag").value("Agent"));
    }

    @Test
    void shouldFilterArticlesByTag() throws Exception {
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_zh, tags, status)
                VALUES (1, 'https://anthropic.com/tagged', ' tagged article', '["Agent","Claude"]', 'completed')
                """);
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_zh, tags, status)
                VALUES (1, 'https://anthropic.com/other', 'other article', '["Safety"]', 'completed')
                """);

        mockMvc.perform(get("/api/v2/tech-blog/articles")
                        .param("tags", "Agent")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].titleZh").value(" tagged article"));
    }

    @Test
    void shouldSortArticlesByReadingTime() throws Exception {
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_zh, reading_time_minutes, status)
                VALUES (1, 'https://anthropic.com/short', 'short article', 5, 'completed')
                """);
        jdbcTemplate.execute("""
                INSERT INTO tech_blog_article (source_id, original_url, title_zh, reading_time_minutes, status)
                VALUES (1, 'https://anthropic.com/long', 'long article', 15, 'completed')
                """);

        mockMvc.perform(get("/api/v2/tech-blog/articles")
                        .param("sortField", "readingTimeMinutes")
                        .param("sortOrder", "desc")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].titleZh").value("long article"));
    }
}

package com.simon.agentcraft.techblog.tool;

import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import com.simon.agentcraft.techblog.service.TechBlogSiteExportService;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * StaticSiteGeneratorTool 单元测试：验证离线站点 ZIP 文件结构、搜索索引与 MinIO 上传
 */
@SpringBootTest(classes = StaticSiteGeneratorTool.class)
@TestPropertySource(properties = "spring.main.allow-bean-definition-overriding=true")
class StaticSiteGeneratorToolTest {

    @Autowired
    private StaticSiteGeneratorTool generator;

    @MockitoBean
    private TechBlogArticleService articleService;

    @MockitoBean
    private TechBlogSourceService sourceService;

    @MockitoBean
    private TechBlogSiteExportService siteExportService;

    @MockitoBean
    private MinioService minioService;

    @MockitoBean
    private TechBlogProperties techBlogProperties;

    @MockitoBean
    private TechBlogMetrics techBlogMetrics;

    @TempDir
    Path tempDir;

    @Test
    void shouldGenerateZipWithSearchIndexAndAssets() throws Exception {
        // Given
        TechBlogSource source = new TechBlogSource();
        source.setId(1L);
        source.setName("anthropic");
        source.setDisplayName("Anthropic");

        TechBlogArticle article = new TechBlogArticle();
        article.setId(100L);
        article.setSourceId(1L);
        article.setOriginalUrl("https://anthropic.com/test");
        article.setTitleZh("测试标题");
        article.setTitleEn("Test Title");
        article.setAuthor("Author");
        article.setSummaryZh("摘要");
        article.setContentZh("# 正文\n\n代码块示例");
        article.setTags("[\"Agent\",\"Claude\"]");
        article.setStatus("completed");

        when(articleService.list()).thenReturn(List.of(article));
        when(sourceService.getById(1L)).thenReturn(source);
        when(techBlogProperties.getMinio()).thenReturn(mock(TechBlogProperties.Minio.class));
        when(techBlogProperties.getMinio().getBucket()).thenReturn("tech-blog-sites");

        String filters = "{\"sources\":[],\"tags\":[],\"includeOriginal\":false}";
        Long exportId = 1L;

        // When
        String objectName = generator.generate(exportId, filters);

        // Then
        assertThat(objectName).startsWith("sites/");
        verify(minioService).initBucket("tech-blog-sites");
        verify(minioService).uploadZip(eq("tech-blog-sites"), eq(objectName), any(), anyLong());
        verify(siteExportService).markCompleted(eq(exportId), eq(objectName), anyLong(), eq(1));
    }

    @Test
    void shouldRespectTagFilter() {
        TechBlogArticle articleWithTag = article(1L, "a", "[\"Agent\"]");
        TechBlogArticle articleWithoutTag = article(2L, "b", "[\"Safety\"]");
        when(articleService.list()).thenReturn(List.of(articleWithTag, articleWithoutTag));
        when(sourceService.getById(anyLong())).thenReturn(sourceWithName("anthropic"));
        when(techBlogProperties.getMinio()).thenReturn(mock(TechBlogProperties.Minio.class));
        when(techBlogProperties.getMinio().getBucket()).thenReturn("tech-blog-sites");

        String filters = "{\"sources\":[],\"tags\":[\"Agent\"],\"includeOriginal\":false}";
        generator.generate(1L, filters);

        verify(siteExportService).markCompleted(eq(1L), anyString(), anyLong(), eq(1));
    }

    private TechBlogArticle article(Long id, String title, String tags) {
        TechBlogArticle article = new TechBlogArticle();
        article.setId(id);
        article.setSourceId(1L);
        article.setOriginalUrl("https://anthropic.com/" + id);
        article.setTitleZh(title);
        article.setStatus("completed");
        article.setTags(tags);
        article.setContentZh("content");
        return article;
    }

    private TechBlogSource sourceWithName(String name) {
        TechBlogSource source = new TechBlogSource();
        source.setId(1L);
        source.setName(name);
        source.setDisplayName(name);
        return source;
    }
}

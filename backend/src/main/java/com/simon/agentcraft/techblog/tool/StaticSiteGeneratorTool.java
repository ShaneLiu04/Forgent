package com.simon.agentcraft.techblog.tool;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import com.simon.agentcraft.techblog.service.TechBlogSiteExportService;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.DateFormatUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * MCP Tool：离线静态站点生成
 *
 * <p>按筛选条件读取文章，生成可离线运行的静态站点 ZIP 并上传 MinIO。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StaticSiteGeneratorTool {

    public static final String TOOL_NAME = "static_site_generate";

    private final TechBlogArticleService articleService;
    private final TechBlogSourceService sourceService;
    private final TechBlogSiteExportService siteExportService;
    private final MinioService minioService;
    private final TechBlogProperties techBlogProperties;
    private final TechBlogMetrics techBlogMetrics;

    private String indexTemplate;
    private String searchTemplate;
    private String articleTemplate;
    private String cssTemplate;
    private String highlightCssTemplate;
    private String appJsTemplate;
    private String flexsearchJs;
    private String highlightJs;

    @PostConstruct
    public void init() {
        try {
            indexTemplate = loadTemplate("index.html");
            searchTemplate = loadTemplate("search.html");
            articleTemplate = loadTemplate("article.html");
            cssTemplate = loadTemplate("css/style.css");
            highlightCssTemplate = loadTemplate("css/highlight.min.css");
            appJsTemplate = loadTemplate("js/app.js");
            flexsearchJs = loadTemplate("js/flexsearch.bundle.js");
            highlightJs = loadTemplate("js/highlight.min.js");
        } catch (Exception e) {
            log.warn("[StaticSiteGeneratorTool] 模板加载失败，将使用内联模板: {}", e.getMessage());
        }
    }

    private String loadTemplate(String path) throws IOException {
        ClassPathResource resource = new ClassPathResource("tech-blog-static/" + path);
        if (!resource.exists()) {
            throw new IOException("模板不存在: " + path);
        }
        return StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
    }

    /**
     * 生成离线站点
     *
     * @param exportId   导出记录 ID
     * @param filters    筛选条件 JSON
     * @return MinIO 对象路径
     */
    @Tool(description = "生成 TechBlogHub 离线静态站点：按筛选条件打包文章为可离线浏览的 ZIP")
    public String generate(
            @ToolParam(description = "导出记录 ID") Long exportId,
            @ToolParam(description = "筛选条件 JSON") String filters) {
        long start = System.currentTimeMillis();
        try {
            SiteFilters siteFilters = JSON.parseObject(filters, SiteFilters.class);
            List<TechBlogArticle> articles = listArticles(siteFilters);

            File tempDir = createTempSite(articles, siteFilters);
            File zipFile = new File(tempDir.getParent(), tempDir.getName() + ".zip");
            zipDirectory(tempDir, zipFile);

            minioService.initBucket(techBlogProperties.getMinio().getBucket());
            String objectName = "sites/" + UUID.randomUUID() + ".zip";
            try (InputStream is = new FileInputStream(zipFile)) {
                minioService.uploadZip(techBlogProperties.getMinio().getBucket(), objectName, is, zipFile.length());
            }

            siteExportService.markCompleted(exportId, objectName, zipFile.length(), articles.size());
            techBlogMetrics.recordExportDuration(System.currentTimeMillis() - start, "static-site");
            techBlogMetrics.recordExportSize(zipFile.length(), "static-site");

            // 清理临时文件
            deleteDirectory(tempDir);
            zipFile.delete();
            return objectName;
        } catch (Exception e) {
            log.error("[StaticSiteGeneratorTool] 站点生成失败: exportId={}", exportId, e);
            siteExportService.markFailed(exportId, e.getMessage());
            return null;
        }
    }

    private List<TechBlogArticle> listArticles(SiteFilters filters) {
        List<TechBlogArticle> articles = articleService.list().stream()
                .filter(a -> "completed".equals(a.getStatus()) || "partial".equals(a.getStatus()))
                .filter(a -> filters.sources == null || filters.sources.isEmpty() || matchSource(a, filters.sources))
                .filter(a -> filters.since == null || (a.getPublishDate() != null && !a.getPublishDate().isBefore(filters.since)))
                .filter(a -> filters.until == null || (a.getPublishDate() != null && !a.getPublishDate().isAfter(filters.until)))
                .filter(a -> filters.tags == null || filters.tags.isEmpty() || matchTags(a, filters.tags))
                .sorted((a, b) -> {
                    if (a.getPublishDate() == null) return 1;
                    if (b.getPublishDate() == null) return -1;
                    return b.getPublishDate().compareTo(a.getPublishDate());
                })
                .collect(Collectors.toList());
        return articles;
    }

    private boolean matchSource(TechBlogArticle article, List<String> sources) {
        TechBlogSource source = sourceService.getById(article.getSourceId());
        return source != null && sources.contains(source.getName());
    }

    private boolean matchTags(TechBlogArticle article, List<String> tags) {
        List<String> articleTags = parseTags(article.getTags());
        return articleTags.stream().anyMatch(tags::contains);
    }

    private File createTempSite(List<TechBlogArticle> articles, SiteFilters filters) throws IOException {
        File tempDir = new File(System.getProperty("java.io.tmpdir"), "tech-blog-site-" + UUID.randomUUID());
        tempDir.mkdirs();

        File cssDir = new File(tempDir, "css");
        File jsDir = new File(tempDir, "js");
        File articlesDir = new File(tempDir, "articles");
        cssDir.mkdirs();
        jsDir.mkdirs();
        articlesDir.mkdirs();

        // 写入 CSS
        writeFile(new File(cssDir, "style.css"), cssTemplate != null ? cssTemplate : defaultCss());
        writeFile(new File(cssDir, "highlight.min.css"), highlightCssTemplate != null ? highlightCssTemplate : "");

        // 写入文章 JSON 并构建搜索文档
        List<JSONObject> articleMetas = new ArrayList<>();
        List<JSONObject> searchDocs = new ArrayList<>();
        for (TechBlogArticle article : articles) {
            TechBlogSource source = sourceService.getById(article.getSourceId());
            JSONObject meta = new JSONObject();
            meta.put("id", article.getId());
            meta.put("source", source != null ? source.getName() : "");
            meta.put("sourceDisplayName", source != null ? source.getDisplayName() : "");
            meta.put("titleZh", article.getTitleZh());
            meta.put("titleEn", article.getTitleEn());
            meta.put("author", article.getAuthor());
            meta.put("publishDate", article.getPublishDate() != null ? article.getPublishDate().toString() : "");
            meta.put("summaryZh", article.getSummaryZh());
            meta.put("readingTimeMinutes", article.getReadingTimeMinutes());
            meta.put("tags", parseTags(article.getTags()));
            meta.put("originalUrl", article.getOriginalUrl());
            articleMetas.add(meta);

            JSONObject articleData = new JSONObject();
            articleData.putAll(meta);
            articleData.put("contentZh", article.getContentZh());
            articleData.put("contentEn", filters.includeOriginal ? article.getContentEn() : null);
            writeFile(new File(articlesDir, article.getId() + ".json"), JSON.toJSONString(articleData));

            // 搜索文档：截断正文避免索引过大
            JSONObject doc = new JSONObject();
            doc.put("id", article.getId());
            doc.put("titleZh", article.getTitleZh());
            doc.put("titleEn", article.getTitleEn());
            doc.put("summaryZh", article.getSummaryZh());
            doc.put("contentZh", truncateForIndex(article.getContentZh(), 8000));
            doc.put("tags", String.join(" ", parseTags(article.getTags())));
            searchDocs.add(doc);
        }

        // 写入索引 JS
        JSONObject data = new JSONObject();
        data.put("articles", articleMetas);
        data.put("generatedAt", DateFormatUtils.format(new Date(), "yyyy-MM-dd HH:mm:ss"));
        data.put("total", articles.size());
        writeFile(new File(jsDir, "data.js"), "window.TECH_BLOG_DATA = " + JSON.toJSONString(data) + ";");

        // 写入 FlexSearch 索引数据与库
        JSONObject searchIndex = new JSONObject();
        searchIndex.put("docs", searchDocs);
        writeFile(new File(jsDir, "search-index.js"), "window.TECH_BLOG_SEARCH_INDEX = " + JSON.toJSONString(searchIndex) + ";");
        writeFile(new File(jsDir, "flexsearch.bundle.js"), flexsearchJs != null ? flexsearchJs : "");
        writeFile(new File(jsDir, "highlight.min.js"), highlightJs != null ? highlightJs : "");

        // 写入应用 JS
        writeFile(new File(jsDir, "app.js"), appJsTemplate != null ? appJsTemplate : defaultAppJs());

        // 写入 HTML
        writeFile(new File(tempDir, "index.html"), indexTemplate != null ? indexTemplate : defaultIndexHtml());
        writeFile(new File(tempDir, "search.html"), searchTemplate != null ? searchTemplate : defaultSearchHtml());
        writeFile(new File(tempDir, "article.html"), articleTemplate != null ? articleTemplate : defaultArticleHtml());
        writeFile(new File(tempDir, "manifest.json"), defaultManifest());
        writeFile(new File(tempDir, "service-worker.js"), defaultServiceWorker());

        return tempDir;
    }

    private String truncateForIndex(String text, int maxChars) {
        if (text == null) return "";
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    private void writeFile(File file, String content) throws IOException {
        try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
            writer.write(content != null ? content : "");
        }
    }

    private void zipDirectory(File sourceDir, File zipFile) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            zipRecursive(sourceDir, sourceDir.getName(), zos);
        }
    }

    private void zipRecursive(File file, String name, ZipOutputStream zos) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    zipRecursive(child, name + "/" + child.getName(), zos);
                }
            }
        } else {
            zos.putNextEntry(new ZipEntry(name));
            try (FileInputStream fis = new FileInputStream(file)) {
                fis.transferTo(zos);
            }
            zos.closeEntry();
        }
    }

    private void deleteDirectory(File dir) {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteDirectory(file);
                } else {
                    file.delete();
                }
            }
        }
        dir.delete();
    }

    private List<String> parseTags(String tagsJson) {
        if (!org.springframework.util.StringUtils.hasText(tagsJson)) return new ArrayList<>();
        try {
            return JSON.parseArray(tagsJson, String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static class SiteFilters {
        public List<String> sources;
        public List<String> tags;
        public LocalDate since;
        public LocalDate until;
        public boolean includeOriginal;
    }

    // 默认模板占位
    private String defaultCss() { return "/* Liquid Glass minimal */"; }
    private String defaultAppJs() { return "console.log('TechBlogHub offline site');"; }
    private String defaultIndexHtml() { return "<html><head><title>TechBlogHub</title></head><body><div id=app></div><script src=js/data.js></script><script src=js/app.js></script></body></html>"; }
    private String defaultSearchHtml() { return "<html><head><title>Search</title></head><body><div id=app></div><script src=js/flexsearch.bundle.js></script><script src=js/data.js></script><script src=js/search-index.js></script><script src=js/app.js></script></body></html>"; }
    private String defaultArticleHtml() { return "<html><head><title>Article</title></head><body><div id=app></div><script src=js/highlight.min.js></script><script src=js/data.js></script><script src=js/app.js></script></body></html>"; }
    private String defaultManifest() { return "{\"name\":\"TechBlogHub\",\"start_url\":\"/index.html\"}"; }
    private String defaultServiceWorker() { return "self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));"; }
}

package com.simon.agentcraft.techblog.tool;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.mcp.WebSearchTool;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import com.simon.agentcraft.techblog.tool.model.DiscoveredArticle;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;
import static org.springframework.util.StringUtils.hasText;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * MCP Tool：博客文章发现
 *
 * <p>支持 RSS/Atom、XML Sitemap、官方 API 与 Tavily 联网搜索 Fallback。</p>
 */
@Slf4j
@Component
public class BlogDiscoveryTool {

    public static final String TOOL_NAME = "blog_discovery";

    private final TechBlogSourceService sourceService;
    private final WebSearchTool webSearchTool;
    private final TechBlogMetrics techBlogMetrics;
    private final TechBlogProperties techBlogProperties;
    private final AiConfigHolder aiConfigHolder;

    public BlogDiscoveryTool(TechBlogSourceService sourceService,
                             WebSearchTool webSearchTool,
                             TechBlogMetrics techBlogMetrics,
                             TechBlogProperties techBlogProperties,
                             @Lazy AiConfigHolder aiConfigHolder) {
        this.sourceService = sourceService;
        this.webSearchTool = webSearchTool;
        this.techBlogMetrics = techBlogMetrics;
        this.techBlogProperties = techBlogProperties;
        this.aiConfigHolder = aiConfigHolder;
    }

    private static final DateTimeFormatter[] DATE_FORMATTERS = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    };

    /**
     * 发现指定厂商的最新博客文章
     *
     * @param sourceName  厂商名称（如 anthropic）
     * @param maxArticles 最大返回数量
     * @param since       起始日期（ISO yyyy-MM-dd，可选）
     * @return 文章元数据列表
     */
    @Tool(description = "发现 AI 大厂技术博客：按厂商名称从 RSS/Sitemap/API 获取最新文章索引，支持时间范围过滤")
    public List<DiscoveredArticle> discover(
            @ToolParam(description = "厂商名称，如 anthropic / openai / google_deepmind / meta_ai") String sourceName,
            @ToolParam(description = "最大返回数量") int maxArticles,
            @ToolParam(description = "起始日期 yyyy-MM-dd，可选") String since) {

        TechBlogSource source = sourceService.getByName(sourceName);
        if (source == null) {
            log.warn("[BlogDiscoveryTool] 来源不存在: {}", sourceName);
            return List.of();
        }
        if (source.getIsActive() == null || source.getIsActive() != 1) {
            log.warn("[BlogDiscoveryTool] 来源未启用: {}", sourceName);
            return List.of();
        }

        List<DiscoveredArticle> articles;
        try {
            articles = switch (source.getCrawlStrategy()) {
                case "rss" -> discoverFromRss(source, maxArticles);
                case "sitemap" -> discoverFromSitemap(source, maxArticles);
                case "api" -> discoverFromApi(source, maxArticles);
                default -> discoverFromRss(source, maxArticles);
            };
        } catch (Exception e) {
            log.warn("[BlogDiscoveryTool] 主发现策略失败: source={}, strategy={}, error={}",
                    sourceName, source.getCrawlStrategy(), e.getMessage());
            articles = Collections.emptyList();
        }

        if (articles.isEmpty() && aiConfigHolder.getBoolean("web_search.enabled", false)) {
            articles = discoverFromTavilyFallback(source, maxArticles);
        }

        LocalDate sinceDate = parseDate(since);
        List<DiscoveredArticle> filtered = articles.stream()
                .filter(a -> sinceDate == null || (a.getPublishDate() != null && !a.getPublishDate().isBefore(sinceDate)))
                .limit(maxArticles)
                .collect(Collectors.toList());

        techBlogMetrics.incrementDiscoveryFound(sourceName, filtered.size());
        log.info("[BlogDiscoveryTool] source={} found={}", sourceName, filtered.size());
        return filtered;
    }

    private List<DiscoveredArticle> discoverFromRss(TechBlogSource source, int maxArticles) throws Exception {
        if (!org.springframework.util.StringUtils.hasText(source.getRssUrl())) {
            return List.of();
        }
        Thread.sleep(techBlogProperties.getCrawl().getRequestIntervalMs());
        URL feedUrl = new URI(source.getRssUrl()).toURL();
        SyndFeedInput input = new SyndFeedInput();
        try (XmlReader reader = new XmlReader(feedUrl)) {
            SyndFeed feed = input.build(reader);
            List<DiscoveredArticle> results = new ArrayList<>();
            for (Object obj : feed.getEntries()) {
                if (results.size() >= maxArticles) break;
                SyndEntry entry = (SyndEntry) obj;
                DiscoveredArticle article = new DiscoveredArticle();
                article.setTitle(entry.getTitle());
                article.setUrl(entry.getLink());
                article.setAuthor(entry.getAuthor());
                if (entry.getPublishedDate() != null) {
                    article.setPublishDate(entry.getPublishedDate().toInstant()
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate());
                }
                results.add(article);
            }
            return results;
        }
    }

    private List<DiscoveredArticle> discoverFromSitemap(TechBlogSource source, int maxArticles) throws Exception {
        if (!org.springframework.util.StringUtils.hasText(source.getSitemapUrl())) {
            return List.of();
        }
        Thread.sleep(techBlogProperties.getCrawl().getRequestIntervalMs());
        Document doc = SafeJsoupFetcher.fetch(source.getSitemapUrl(), randomUserAgent(), 30000, Parser.xmlParser());

        List<DiscoveredArticle> results = new ArrayList<>();
        for (Element urlEl : doc.select("url")) {
            if (results.size() >= maxArticles) break;
            String loc = urlEl.select("loc").text();
            String lastmod = urlEl.select("lastmod").text();
            if (!org.springframework.util.StringUtils.hasText(loc)) continue;

            DiscoveredArticle article = new DiscoveredArticle();
            article.setUrl(loc);
            article.setPublishDate(parseDate(lastmod));
            results.add(article);
        }
        // 按 lastmod 降序
        results.sort((a, b) -> {
            if (a.getPublishDate() == null) return 1;
            if (b.getPublishDate() == null) return -1;
            return b.getPublishDate().compareTo(a.getPublishDate());
        });
        return results.stream().limit(maxArticles).collect(Collectors.toList());
    }

    private List<DiscoveredArticle> discoverFromApi(TechBlogSource source, int maxArticles) {
        String apiEndpoint = source.getApiEndpoint();
        if (!org.springframework.util.StringUtils.hasText(apiEndpoint)) {
            log.info("[BlogDiscoveryTool] source={} 未配置 api_endpoint，使用 Tavily Fallback", source.getName());
            return discoverFromTavilyFallback(source, maxArticles);
        }
        try {
            Thread.sleep(techBlogProperties.getCrawl().getRequestIntervalMs());
            String json = fetchJson(apiEndpoint);
            List<DiscoveredArticle> articles = parseApiResponse(json, maxArticles);
            if (articles.isEmpty()) {
                log.warn("[BlogDiscoveryTool] API 响应未解析出文章，source={}，降级到 Tavily", source.getName());
                return discoverFromTavilyFallback(source, maxArticles);
            }
            log.info("[BlogDiscoveryTool] API 策略成功，source={}，found={}", source.getName(), articles.size());
            return articles;
        } catch (Exception e) {
            log.warn("[BlogDiscoveryTool] API 策略失败，source={}，error={}，降级到 Tavily",
                    source.getName(), e.getMessage());
            return discoverFromTavilyFallback(source, maxArticles);
        }
    }

    private String fetchJson(String url) throws Exception {
        java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(30))
                .build();
        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(com.simon.agentcraft.security.SafeUrlValidator.validate(url))
                .header("User-Agent", randomUserAgent())
                .header("Accept", "application/json")
                .GET()
                .build();
        java.net.http.HttpResponse<String> response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new RuntimeException("HTTP " + response.statusCode());
        }
        return response.body();
    }

    private List<DiscoveredArticle> parseApiResponse(String json, int maxArticles) {
        JSONArray array;
        try {
            Object parsed = JSON.parse(json);
            if (parsed instanceof JSONArray) {
                array = (JSONArray) parsed;
            } else if (parsed instanceof JSONObject obj) {
                array = obj.getJSONArray("results");
                if (array == null) array = obj.getJSONArray("data");
                if (array == null) array = obj.getJSONArray("articles");
                if (array == null) array = obj.getJSONArray("items");
                if (array == null) array = obj.getJSONArray("posts");
            } else {
                return List.of();
            }
        } catch (Exception e) {
            log.warn("[BlogDiscoveryTool] API 响应 JSON 解析失败: {}", e.getMessage());
            return List.of();
        }
        if (array == null) return List.of();

        List<DiscoveredArticle> results = new ArrayList<>();
        for (int i = 0; i < array.size() && results.size() < maxArticles; i++) {
            JSONObject item = array.getJSONObject(i);
            if (item == null) continue;
            DiscoveredArticle article = new DiscoveredArticle();
            article.setTitle(extractString(item, "title", "title.rendered", "name", "headline"));
            article.setUrl(extractUrl(item));
            article.setAuthor(extractString(item, "author", "author_name", "authorName", "creator"));
            article.setPublishDate(extractDate(item));
            if (org.springframework.util.StringUtils.hasText(article.getUrl())) {
                results.add(article);
            }
        }
        return results;
    }

    private String extractString(JSONObject obj, String... keys) {
        for (String key : keys) {
            Object value = obj.getByPath(key);
            if (value != null && !(value instanceof JSONObject) && !(value instanceof JSONArray)) {
                String text = value.toString();
                if (org.springframework.util.StringUtils.hasText(text)) return text;
            }
        }
        return null;
    }

    private String extractUrl(JSONObject obj) {
        String url = extractString(obj, "url", "link", "href", "permalink");
        if (!org.springframework.util.StringUtils.hasText(url)) {
            url = extractString(obj, "canonical_url", "web_url", "post_url");
        }
        return url;
    }

    private LocalDate extractDate(JSONObject obj) {
        String dateStr = extractString(obj, "publishDate", "publish_date", "publishedAt", "published_at",
                "date", "created_at", "createdAt", "pubDate", "lastmod", "last_modified");
        return parseDate(dateStr);
    }

    private List<DiscoveredArticle> discoverFromTavilyFallback(TechBlogSource source, int maxArticles) {
        String query = "site:" + source.getDomain() + " latest blog";
        try {
            List<RetrievedChunk> chunks = webSearchTool.webSearch(query, maxArticles);
            List<DiscoveredArticle> results = new ArrayList<>();
            for (RetrievedChunk chunk : chunks) {
                DiscoveredArticle article = new DiscoveredArticle();
                article.setTitle(chunk.getSourceName());
                article.setUrl(chunk.getSourceRef());
                results.add(article);
            }
            return results;
        } catch (Exception e) {
            log.warn("[BlogDiscoveryTool] Tavily Fallback 失败: {}", e.getMessage());
            return List.of();
        }
    }

    private LocalDate parseDate(String date) {
        if (!org.springframework.util.StringUtils.hasText(date)) return null;
        String trimmed = date.trim();
        // 尝试取前 10 位 yyyy-MM-dd
        if (trimmed.length() >= 10) {
            try {
                return LocalDate.parse(trimmed.substring(0, 10), DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException ignored) {
            }
        }
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    private String randomUserAgent() {
        List<String> pool = Optional.ofNullable(techBlogProperties.getCrawl().getUserAgentPool())
                .filter(list -> !list.isEmpty())
                .orElse(List.of("Mozilla/5.0 (compatible; AgentCraft-Claw/1.0)"));
        return pool.get((int) (Math.random() * pool.size()));
    }
}

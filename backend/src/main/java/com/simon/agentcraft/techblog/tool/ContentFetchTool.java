package com.simon.agentcraft.techblog.tool;

import com.simon.agentcraft.harness.HarnessEngine;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import com.simon.agentcraft.techblog.tool.model.FetchedContent;
import com.vladsch.flexmark.html2md.converter.FlexmarkHtmlConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Map;
import java.util.Optional;

/**
 * MCP Tool：博客正文抓取
 *
 * <p>优先使用 jsoup 静态抓取并按配置选择器提取正文；
 * 对动态渲染页面可选 Playwright 降级。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContentFetchTool {

    public static final String TOOL_NAME = "content_fetch";

    private final TechBlogSourceService sourceService;
    private final HarnessEngine harnessEngine;
    private final TechBlogMetrics techBlogMetrics;
    private final TechBlogProperties techBlogProperties;

    /**
     * 抓取指定 URL 的博客正文
     *
     * @param url        文章 URL
     * @param sourceName 厂商名称（用于选择正文选择器）
     * @return 抓取结果
     */
    @Tool(description = "抓取博客正文：按 URL 和白名单配置获取英文 Markdown 正文，支持 jsoup 静态抓取与 Playwright 动态渲染降级")
    public FetchedContent fetch(
            @ToolParam(description = "文章原文 URL") String url,
            @ToolParam(description = "厂商名称") String sourceName) {

        HarnessContext context = HarnessContext.builder()
                .level(HarnessLevel.PRE_EXECUTION)
                .inputText(url)
                .attributes(Map.of("url", url))
                .build();
        HarnessDecision decision = harnessEngine.evaluate(context);
        if (!decision.isAllowed()) {
            log.warn("[ContentFetchTool] URL 被 Harness 拦截: url={}, reason={}", url, decision.getReason());
            throw new IllegalArgumentException("URL 被拦截: " + decision.getReason());
        }

        try {
            Thread.sleep(techBlogProperties.getCrawl().getRequestIntervalMs());
            FetchedContent content = fetchWithJsoup(url, sourceName);
            if (isContentValid(content)) {
                return content;
            }
            if (techBlogProperties.getPlaywright().isEnabled()) {
                return fetchWithPlaywright(url, sourceName);
            }
            return content;
        } catch (Exception e) {
            techBlogMetrics.incrementFetchFailed(sourceName != null ? sourceName : "unknown", e.getClass().getSimpleName());
            log.error("[ContentFetchTool] 抓取失败: url={}", url, e);
            throw new RuntimeException("抓取失败: " + e.getMessage());
        }
    }

    private FetchedContent fetchWithJsoup(String url, String sourceName) throws Exception {
        Document doc = SafeJsoupFetcher.fetch(url, randomUserAgent(), 30000, null);

        FetchedContent content = new FetchedContent();
        content.setTitle(extractTitle(doc));
        content.setAuthor(extractAuthor(doc));
        content.setPublishDate(extractPublishDate(doc));

        Element body = selectContent(doc, sourceName);
        content.setHtml(body != null ? body.html() : doc.body().html());
        content.setMarkdown(htmlToMarkdown(content.getHtml()));
        return content;
    }

    private FetchedContent fetchWithPlaywright(String url, String sourceName) {
        try {
            Class<?> playwrightClass = Class.forName("com.microsoft.playwright.Playwright");
            Object playwright = playwrightClass.getMethod("create").invoke(null);
            try {
                Object browser = playwrightClass.getMethod("chromium").invoke(playwright)
                        .getClass().getMethod("launch").invoke(playwrightClass.getMethod("chromium").invoke(playwright));
                Object page = browser.getClass().getMethod("newPage").invoke(browser);
                page.getClass().getMethod("navigate", String.class).invoke(page, url);
                page.getClass().getMethod("waitForLoadState", String.class).invoke(page, techBlogProperties.getPlaywright().getWaitUntil());
                String html = (String) page.getClass().getMethod("content").invoke(page);
                Document doc = Jsoup.parse(html, url);
                FetchedContent content = new FetchedContent();
                content.setTitle(extractTitle(doc));
                content.setAuthor(extractAuthor(doc));
                content.setPublishDate(extractPublishDate(doc));
                Element body = selectContent(doc, sourceName);
                content.setHtml(body != null ? body.html() : doc.body().html());
                content.setMarkdown(htmlToMarkdown(content.getHtml()));
                return content;
            } finally {
                playwrightClass.getMethod("close").invoke(playwright);
            }
        } catch (ClassNotFoundException e) {
            log.warn("[ContentFetchTool] Playwright 未安装，跳过动态渲染");
            throw new RuntimeException("Playwright 未安装");
        } catch (Exception e) {
            log.warn("[ContentFetchTool] Playwright 抓取失败: {}", e.getMessage());
            throw new RuntimeException("Playwright 抓取失败: " + e.getMessage());
        }
    }

    private Element selectContent(Document doc, String sourceName) {
        TechBlogSource source = sourceService.getByName(sourceName);
        String selector = source != null && org.springframework.util.StringUtils.hasText(source.getContentSelector())
                ? source.getContentSelector()
                : null;

        if (selector != null) {
            Element el = doc.selectFirst(selector);
            if (el != null) return el;
        }

        // 通用候选选择器
        String[] candidates = {"article", "main", ".post-content", ".entry-content", ".article-content",
                "[role='main']", ".blog-post-content", ".content"};
        for (String candidate : candidates) {
            Elements elements = doc.select(candidate);
            Optional<Element> longest = elements.stream()
                    .max((a, b) -> Integer.compare(a.text().length(), b.text().length()));
            if (longest.isPresent() && longest.get().text().length() > 200) {
                return longest.get();
            }
        }
        return doc.body();
    }

    private String extractTitle(Document doc) {
        String title = doc.title();
        if (org.springframework.util.StringUtils.hasText(title)) return title;
        Element h1 = doc.selectFirst("h1");
        return h1 != null ? h1.text() : "";
    }

    private String extractAuthor(Document doc) {
        String[] selectors = {
                "meta[name=author]",
                "[rel=author]",
                ".author",
                ".byline"
        };
        for (String selector : selectors) {
            Element el = doc.selectFirst(selector);
            if (el != null) {
                String text = el.attr("content");
                if (!org.springframework.util.StringUtils.hasText(text)) text = el.text();
                if (org.springframework.util.StringUtils.hasText(text)) return text.trim();
            }
        }
        return "";
    }

    private String extractPublishDate(Document doc) {
        String[] selectors = {
                "meta[property=article:published_time]",
                "meta[name=publishedDate]",
                "meta[name=date]",
                "time[datetime]",
                ".published",
                ".post-date"
        };
        for (String selector : selectors) {
            Element el = doc.selectFirst(selector);
            if (el != null) {
                String text = el.attr("content");
                if (!org.springframework.util.StringUtils.hasText(text)) text = el.attr("datetime");
                if (!org.springframework.util.StringUtils.hasText(text)) text = el.text();
                if (org.springframework.util.StringUtils.hasText(text)) return text.trim();
            }
        }
        return "";
    }

    private String htmlToMarkdown(String html) {
        if (html == null) return "";
        return FlexmarkHtmlConverter.builder().build().convert(html);
    }

    private boolean isContentValid(FetchedContent content) {
        return content != null && org.springframework.util.StringUtils.hasText(content.getMarkdown())
                && content.getMarkdown().length() > 200;
    }

    private String randomUserAgent() {
        return techBlogProperties.getCrawl().getUserAgentPool().stream()
                .findFirst()
                .orElse("Mozilla/5.0 (compatible; AgentCraft-Claw/1.0)");
    }
}

package com.simon.agentcraft.techblog.crawl;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.mq.MessageProducer;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.index.TechBlogIndexService;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.review.TechBlogReviewer;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import com.simon.agentcraft.techblog.tool.*;
import com.simon.agentcraft.techblog.tool.model.DiscoveredArticle;
import com.simon.agentcraft.techblog.tool.model.FetchedContent;
import com.simon.agentcraft.techblog.tool.model.ReviewResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * TechBlogHub 抓取编排服务
 *
 * <p>构建 4 层 DAG：Discover → Fetch → [Translate | Summarize | Tag] → Index。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TechBlogCrawlService {

    private final TechBlogSourceService sourceService;
    private final TechBlogArticleService articleService;
    private final BlogDiscoveryTool discoveryTool;
    private final ContentFetchTool contentFetchTool;
    private final TranslationTool translationTool;
    private final SummarizeTool summarizeTool;
    private final TaggingTool taggingTool;
    private final TechBlogReviewer reviewer;
    private final TechBlogIndexService indexService;
    private final TechBlogMetrics techBlogMetrics;
    private final MetricsService metricsService;
    private final MessageProducer messageProducer;

    private final ThreadPoolExecutor techBlogExecutor = new ThreadPoolExecutor(
            2, 4, 60, TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(32),
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    /**
     * 执行抓取任务
     *
     * @param taskId     任务 ID
     * @param userId     用户 ID
     * @param sources    来源列表
     * @param maxArticles 每来源最大数量
     * @param since      起始日期
     * @param until      结束日期
     * @param autoTranslate 是否自动翻译
     * @param emitter    SSE 推送器（可为空）
     */
    public CompletableFuture<Void> executeCrawlTask(String taskId, Long userId, List<String> sources,
                                                     int maxArticles, LocalDate since, LocalDate until,
                                                     boolean autoTranslate, SseEmitter emitter) {
        return CompletableFuture.runAsync(() -> {
            long start = System.currentTimeMillis();
            try {
                sendEvent(emitter, "plan", Map.of(
                        "steps", List.of("discover", "fetch", "translate", "summarize", "tag", "index"),
                        "parallelGroups", List.of(List.of("discover"), List.of("fetch"),
                                List.of("translate", "summarize", "tag"), List.of("index"))
                ));

                // Layer 1: Discover
                sendEvent(emitter, "step", Map.of("step", "discover", "status", "running", "progress", 0));
                List<DiscoveredArticle> discovered = new ArrayList<>();
                List<CompletableFuture<List<DiscoveredArticle>>> discoverFutures = sources.stream()
                        .map(source -> CompletableFuture.supplyAsync(() ->
                                discoveryTool.discover(source, maxArticles, since != null ? since.toString() : null),
                                techBlogExecutor))
                        .toList();
                for (CompletableFuture<List<DiscoveredArticle>> future : discoverFutures) {
                    discovered.addAll(future.get());
                }
                // URL 去重
                Map<String, DiscoveredArticle> unique = new LinkedHashMap<>();
                for (DiscoveredArticle article : discovered) {
                    if (article.getUrl() != null) {
                        unique.put(article.getUrl(), article);
                    }
                }
                discovered = new ArrayList<>(unique.values());
                sendEvent(emitter, "step", Map.of("step", "discover", "status", "completed", "progress", 100,
                        "result", Map.of("articleCount", discovered.size())));

                // Layer 2: Fetch（改为发送 MQ 消息，Worker 进程负责实际抓取）
                sendEvent(emitter, "step", Map.of("step", "fetch", "status", "running", "progress", 0));
                List<TechBlogArticle> articles = Collections.synchronizedList(new ArrayList<>());
                for (DiscoveredArticle article : discovered) {
                    TechBlogArticle saved = saveDiscoveredArticle(taskId, article);
                    if (saved != null) {
                        articles.add(saved);
                        // 发送 MQ 消息，Worker 负责抓取
                        messageProducer.sendTechBlogCrawlTask(
                                article.getUrl(), guessSourceName(article.getUrl()), taskId, saved.getId(), autoTranslate);
                    }
                }
                sendEvent(emitter, "step", Map.of("step", "fetch", "status", "queued", "progress", 100,
                        "result", Map.of("articleCount", articles.size())));

                // Layer 3/4: 加工和索引由 TechBlogCrawlConsumer 在 Fetch 完成后触发
                // 此处不再同步执行，返回任务已排队

                long duration = System.currentTimeMillis() - start;
                techBlogMetrics.recordCrawlDuration(duration, "all", "success");
                sendEvent(emitter, "done", Map.of("taskId", taskId, "status", "completed",
                        "summary", Map.of("total", discovered.size(), "success", articles.size(), "failed",
                                discovered.size() - articles.size(), "durationSeconds", duration / 1000)));
            } catch (Exception e) {
                long duration = System.currentTimeMillis() - start;
                techBlogMetrics.recordCrawlDuration(duration, "all", "failed");
                log.error("[TechBlogCrawlService] 任务执行失败: taskId={}", taskId, e);
                sendEvent(emitter, "done", Map.of("taskId", taskId, "status", "failed",
                        "summary", Map.of("error", e.getMessage())));
            }
        }, techBlogExecutor);
    }

    public void processArticle(TechBlogArticle article, boolean autoTranslate, SseEmitter emitter) {
        try {
            sendEvent(emitter, "agent", Map.of("agent", "Analyst", "action", "translate", "articleId", article.getId(), "status", "running"));

            String contentZh = autoTranslate ? translationTool.translate(article.getContentEn()) : article.getContentEn();
            article.setContentZh(contentZh);
            article.setStatus("translated");

            String summary = summarizeTool.summarize(article.getTitleZh() != null ? article.getTitleZh() : article.getTitleEn(), contentZh);
            article.setSummaryZh(summary);
            article.setStatus("summarized");

            int readingTime = summarizeTool.estimateReadingTime(contentZh);
            article.setReadingTimeMinutes(readingTime);

            List<String> tags = taggingTool.tag(
                    article.getTitleZh() != null ? article.getTitleZh() : article.getTitleEn(),
                    summary,
                    contentZh.length() > 1000 ? contentZh.substring(0, 1000) : contentZh);
            article.setTags(JSON.toJSONString(tags));
            article.setStatus("tagged");

            // Review
            sendEvent(emitter, "review", Map.of("agent", "Reviewer", "articleId", article.getId(), "status", "running"));
            ReviewResult review = reviewer.review("unknown", article.getContentEn(), contentZh, summary, tags);
            sendEvent(emitter, "review", Map.of("agent", "Reviewer", "articleId", article.getId(),
                    "scores", review.getScores(), "decision", review.isPassed() ? "PASS" : "WARN"));

            article.setStatus(review.isPassed() ? "completed" : "partial");
            articleService.updateById(article);
        } catch (Exception e) {
            log.warn("[TechBlogCrawlService] 文章加工失败: articleId={}", article.getId(), e);
            article.setStatus("partial");
            article.setFailReason(e.getMessage());
            articleService.updateById(article);
        }
    }

    private TechBlogArticle saveDiscoveredArticle(String taskId, DiscoveredArticle discovered) {
        if (articleService.getByOriginalUrl(discovered.getUrl()) != null) {
            return null;
        }
        TechBlogSource source = sourceService.getByName(guessSourceName(discovered.getUrl()));
        if (source == null) return null;

        TechBlogArticle article = new TechBlogArticle();
        article.setSourceId(source.getId());
        article.setOriginalUrl(discovered.getUrl());
        article.setTitleEn(discovered.getTitle());
        article.setAuthor(discovered.getAuthor());
        article.setPublishDate(discovered.getPublishDate());
        article.setStatus("pending");
        article.setCrawlTaskId(taskId);
        articleService.save(article);
        return article;
    }

    /**
     * 单篇文章索引（供 TechBlogCrawlConsumer 在 Fetch 完成后调用）
     */
    public void indexSingleArticle(TechBlogArticle article) {
        if (!"completed".equals(article.getStatus()) && !"partial".equals(article.getStatus())) {
            return;
        }
        TechBlogSource source = sourceService.getById(article.getSourceId());
        String vectorId = indexService.indexArticle(article.getId(), article.getSourceId(),
                article.getContentZh(), article.getPublishDate() != null ? article.getPublishDate().toString() : null,
                parseTags(article.getTags()));
        article.setVectorId(vectorId);
        articleService.updateById(article);
        techBlogMetrics.incrementArticleCount(source != null ? source.getName() : "unknown", article.getStatus());
    }

    private String guessSourceName(String url) {
        String lower = url.toLowerCase();
        if (lower.contains("anthropic.com")) return "anthropic";
        if (lower.contains("openai.com")) return "openai";
        if (lower.contains("deepmind.google")) return "google_deepmind";
        if (lower.contains("ai.meta.com")) return "meta_ai";
        return "unknown";
    }

    private LocalDate parseDate(String date) {
        if (!org.springframework.util.StringUtils.hasText(date)) return null;
        try {
            return LocalDate.parse(date.substring(0, 10), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> parseTags(String tagsJson) {
        if (!org.springframework.util.StringUtils.hasText(tagsJson)) return List.of();
        try {
            return JSON.parseArray(tagsJson, String.class);
        } catch (Exception e) {
            return List.of();
        }
    }

    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event().name(eventName).data(JSON.toJSONString(data)));
        } catch (IOException e) {
            log.warn("[TechBlogCrawlService] SSE 发送失败: {}", e.getMessage());
        }
    }
}

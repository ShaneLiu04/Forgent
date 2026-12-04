package com.simon.agentcraft.techblog.metrics;

import com.simon.agentcraft.metrics.MetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * TechBlogHub 指标埋点
 */
@Component
@RequiredArgsConstructor
public class TechBlogMetrics {

    private final MetricsService metricsService;

    public static final String CRAWL_DURATION = "techblog.crawl.duration";
    public static final String ARTICLE_COUNT = "techblog.article.count";
    public static final String DISCOVERY_FOUND = "techblog.discovery.found";
    public static final String FETCH_FAILED = "techblog.fetch.failed";
    public static final String TRANSLATION_SCORE = "techblog.translation.score";
    public static final String REVIEW_SCORE = "techblog.review.score";
    public static final String EXPORT_DURATION = "techblog.export.duration";
    public static final String EXPORT_SIZE = "techblog.export.size";

    public void recordCrawlDuration(long millis, String source, String status) {
        metricsService.record(CRAWL_DURATION, millis, "source", source, "status", status);
    }

    public void incrementArticleCount(String source, String status) {
        metricsService.increment(ARTICLE_COUNT, "source", source, "status", status);
    }

    public void incrementDiscoveryFound(String source, int count) {
        for (int i = 0; i < count; i++) {
            metricsService.increment(DISCOVERY_FOUND, "source", source);
        }
    }

    public void incrementFetchFailed(String source, String reason) {
        metricsService.increment(FETCH_FAILED, "source", source, "reason", reason);
    }

    public void recordTranslationScore(String source, double score) {
        // Gauge 需要通过其他方式记录，这里简化为计数器阈值区间
        metricsService.increment(TRANSLATION_SCORE, "source", source, "score_bucket", scoreBucket(score));
    }

    public void recordReviewScore(String source, String dimension, double score) {
        metricsService.increment(REVIEW_SCORE, "source", source, "dimension", dimension, "score_bucket", scoreBucket(score));
    }

    public void recordExportDuration(long millis, String format) {
        metricsService.record(EXPORT_DURATION, millis, "format", format);
    }

    public void recordExportSize(long bytes, String format) {
        metricsService.record(EXPORT_SIZE, bytes, "format", format);
    }

    private String scoreBucket(double score) {
        if (score >= 0.9) return "0.9+";
        if (score >= 0.8) return "0.8-0.9";
        if (score >= 0.6) return "0.6-0.8";
        return "<0.6";
    }
}

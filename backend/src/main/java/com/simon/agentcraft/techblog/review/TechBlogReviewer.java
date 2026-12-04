package com.simon.agentcraft.techblog.review;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.metrics.TechBlogMetrics;
import com.simon.agentcraft.techblog.tool.PromptLoader;
import com.simon.agentcraft.techblog.tool.model.ReviewResult;
import com.simon.agentcraft.techblog.tool.model.ReviewScores;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * TechBlogHub Reviewer Agent
 *
 * <p>对翻译、摘要、标签进行四维度评分，未达标自动重试。</p>
 */
@Slf4j
@Component
public class TechBlogReviewer {

    private final AiConfigHolder aiConfigHolder;
    private final TechBlogProperties techBlogProperties;
    private final TechBlogMetrics techBlogMetrics;

    public TechBlogReviewer(@Lazy AiConfigHolder aiConfigHolder,
                            TechBlogProperties techBlogProperties,
                            TechBlogMetrics techBlogMetrics) {
        this.aiConfigHolder = aiConfigHolder;
        this.techBlogProperties = techBlogProperties;
        this.techBlogMetrics = techBlogMetrics;
    }

    /**
     * 执行 Review，未达标时重试
     *
     * @param sourceName  来源厂商
     * @param original    英文原文
     * @param translation 中文翻译
     * @param summary     中文摘要
     * @param tags        标签列表
     * @return Review 结果
     */
    public ReviewResult review(String sourceName, String original, String translation, String summary, List<String> tags) {
        double threshold = techBlogProperties.getReviewer().getThreshold();
        int maxRetries = techBlogProperties.getReviewer().getMaxRetries();

        ReviewResult best = null;
        for (int i = 0; i <= maxRetries; i++) {
            ReviewResult result = evaluate(original, translation, summary, tags, threshold);
            recordScores(sourceName, result);
            if (result.isPassed()) {
                return result;
            }
            best = better(best, result);
            if (i < maxRetries) {
                log.info("[TechBlogReviewer] 评分未达标，触发第 {} 轮重试", i + 1);
            }
        }
        log.warn("[TechBlogReviewer] 已达到最大重试次数，返回最佳结果");
        return best != null ? best : failResult(threshold);
    }

    private ReviewResult evaluate(String original, String translation, String summary, List<String> tags, double threshold) {
        String promptText = PromptLoader.load("tech-blog-review.txt", Map.of(
                "original", StringUtils.defaultString(original),
                "translation", StringUtils.defaultString(translation),
                "summary", StringUtils.defaultString(summary),
                "tags", tags != null ? String.join(",", tags) : ""));

        try {
            ChatModel model = aiConfigHolder.getChatModel();
            String json = model.call(new Prompt(new UserMessage(promptText)))
                    .getResult()
                    .getOutput()
                    .getText();
            JSONObject obj = JSON.parseObject(json);
            if (obj == null) return failResult(threshold);

            JSONObject scoresObj = obj.getJSONObject("scores");
            ReviewScores scores = new ReviewScores();
            scores.setFactuality(scoresObj.getDoubleValue("factuality"));
            scores.setCompleteness(scoresObj.getDoubleValue("completeness"));
            scores.setSafety(scoresObj.getDoubleValue("safety"));
            scores.setFormat(scoresObj.getDoubleValue("format"));

            ReviewResult result = new ReviewResult();
            result.setScores(scores);
            result.setSuggestions(obj.getString("suggestions"));
            result.setThreshold(threshold);
            result.setPassed(scores.allAbove(threshold));
            return result;
        } catch (Exception e) {
            log.warn("[TechBlogReviewer] Review 调用失败: {}", e.getMessage());
            return failResult(threshold);
        }
    }

    private void recordScores(String sourceName, ReviewResult result) {
        if (result == null || result.getScores() == null) return;
        ReviewScores scores = result.getScores();
        techBlogMetrics.recordReviewScore(sourceName, "factuality", scores.getFactuality());
        techBlogMetrics.recordReviewScore(sourceName, "completeness", scores.getCompleteness());
        techBlogMetrics.recordReviewScore(sourceName, "safety", scores.getSafety());
        techBlogMetrics.recordReviewScore(sourceName, "format", scores.getFormat());
    }

    private ReviewResult better(ReviewResult a, ReviewResult b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.getScores().average() >= b.getScores().average() ? a : b;
    }

    private ReviewResult failResult(double threshold) {
        ReviewScores scores = new ReviewScores();
        scores.setFactuality(0.0);
        scores.setCompleteness(0.0);
        scores.setSafety(0.0);
        scores.setFormat(0.0);
        ReviewResult result = new ReviewResult();
        result.setScores(scores);
        result.setPassed(false);
        result.setThreshold(threshold);
        result.setSuggestions("Reviewer 调用失败");
        return result;
    }
}

package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.entity.EpisodicMemory;
import com.simon.agentcraft.mapper.EpisodicMemoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 情景记忆服务。
 *
 * <p>记录历史 Craft 执行片段，支持按用户、任务类型与目标相似度召回。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodicMemoryService {

    private final EpisodicMemoryMapper episodicMemoryMapper;

    /**
     * 保存步骤级经验。
     */
    public EpisodicMemory saveEpisode(Long userId, String craftId, String taskType,
                                      CraftTask.Step step, String resultSummary, boolean success,
                                      Double qualityScore) {
        EpisodicMemory episode = new EpisodicMemory();
        episode.setEpisodeId("ep_" + UUID.randomUUID().toString().replace("-", ""));
        episode.setUserId(userId);
        episode.setCraftId(craftId);
        episode.setTaskType(StringUtils.hasText(taskType) ? taskType : "GENERIC");
        episode.setStepId(step != null ? step.getId() : null);
        episode.setStepName(step != null ? step.getName() : null);
        episode.setGoal(null);
        episode.setContextSummary(step != null ? step.getDescription() : null);
        episode.setResultSummary(resultSummary);
        episode.setSuccess(success ? 1 : 0);
        episode.setQualityScore(qualityScore != null ? BigDecimal.valueOf(qualityScore) : null);
        episode.setToolsUsed(step != null && step.getTools() != null
                ? String.join(",", step.getTools()) : null);
        episode.setRecalledCount(0);
        episode.setCreateTime(LocalDateTime.now());

        episodicMemoryMapper.insert(episode);
        log.info("[EpisodicMemoryService] 保存情景记忆: userId={}, craftId={}, step={}",
                userId, craftId, episode.getStepName());
        return episode;
    }

    /**
     * 保存 Craft 级经验。
     */
    public EpisodicMemory saveEpisode(Long userId, String craftId, String taskType,
                                      String goal, String contextSummary, String resultSummary,
                                      boolean success, Double qualityScore) {
        EpisodicMemory episode = new EpisodicMemory();
        episode.setEpisodeId("ep_" + UUID.randomUUID().toString().replace("-", ""));
        episode.setUserId(userId);
        episode.setCraftId(craftId);
        episode.setTaskType(StringUtils.hasText(taskType) ? taskType : "GENERIC");
        episode.setGoal(goal);
        episode.setContextSummary(contextSummary);
        episode.setResultSummary(resultSummary);
        episode.setSuccess(success ? 1 : 0);
        episode.setQualityScore(qualityScore != null ? BigDecimal.valueOf(qualityScore) : null);
        episode.setRecalledCount(0);
        episode.setCreateTime(LocalDateTime.now());

        episodicMemoryMapper.insert(episode);
        log.info("[EpisodicMemoryService] 保存 Craft 级情景记忆: userId={}, craftId={}", userId, craftId);
        return episode;
    }

    /**
     * 按用户与任务类型召回情景记忆。
     */
    public List<EpisodicMemory> recallByUser(Long userId, String taskType, int limit) {
        return episodicMemoryMapper.recallByUserAndTaskType(userId, taskType, limit);
    }

    /**
     * 按目标相似度召回。
     */
    public List<EpisodicMemory> recallByGoal(Long userId, String taskType, String goal, int limit) {
        List<EpisodicMemory> candidates = recallByUser(userId, taskType, limit * 3);
        if (!StringUtils.hasText(goal) || candidates.isEmpty()) {
            return candidates.stream().limit(limit).toList();
        }

        Set<String> queryTerms = tokenize(goal);
        return candidates.stream()
                .filter(e -> score(e, queryTerms) > 0 || queryTerms.isEmpty())
                .sorted((a, b) -> Double.compare(score(b, queryTerms), score(a, queryTerms)))
                .limit(limit)
                .peek(this::touchRecalled)
                .toList();
    }

    /**
     * 更新被召回统计。
     */
    public void touchRecalled(EpisodicMemory episode) {
        if (episode == null || !StringUtils.hasText(episode.getEpisodeId())) {
            return;
        }
        episodicMemoryMapper.incrementRecalledCount(episode.getEpisodeId());
    }

    private double score(EpisodicMemory episode, Set<String> queryTerms) {
        if (queryTerms.isEmpty()) {
            return episode.getQualityScore() != null ? episode.getQualityScore().doubleValue() : 1.0;
        }
        String text = String.join(" ",
                nullToEmpty(episode.getGoal()),
                nullToEmpty(episode.getContextSummary()),
                nullToEmpty(episode.getResultSummary()),
                nullToEmpty(episode.getStepName()));
        double overlap = overlapScore(queryTerms, tokenize(text));
        double quality = episode.getQualityScore() != null ? episode.getQualityScore().doubleValue() : 0.5;
        double successBoost = Integer.valueOf(1).equals(episode.getSuccess()) ? 1.2 : 0.8;
        return overlap * (quality + 0.5) * successBoost;
    }

    private double overlapScore(Set<String> queryTerms, Set<String> memoryTerms) {
        if (queryTerms.isEmpty() || memoryTerms.isEmpty()) {
            return 0.0;
        }
        long hits = queryTerms.stream().filter(memoryTerms::contains).count();
        return hits / (double) queryTerms.size();
    }

    private Set<String> tokenize(String text) {
        if (!StringUtils.hasText(text)) {
            return Collections.emptySet();
        }
        String cleaned = text.replaceAll("[^\\u4e00-\\u9fa5a-zA-Z0-9_]", " ").toLowerCase();
        Set<String> tokens = new HashSet<>();
        for (String token : cleaned.split("\\s+")) {
            if (token.isBlank()) continue;
            tokens.add(token);
            if (token.matches("[\\u4e00-\\u9fa5]+") && token.length() >= 4) {
                for (int i = 0; i <= token.length() - 2; i++) {
                    tokens.add(token.substring(i, i + 2));
                }
            }
        }
        return tokens;
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}

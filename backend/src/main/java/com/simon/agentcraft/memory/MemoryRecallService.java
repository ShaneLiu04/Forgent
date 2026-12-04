package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.CraftTask;
import com.simon.agentcraft.entity.EpisodicMemory;
import com.simon.agentcraft.entity.SemanticMemory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 长期记忆召回服务。
 *
 * <p>在 Swarm 执行步骤前与 CraftEngine Observe 阶段，根据目标、步骤与历史上下文，
 * 从 Semantic / Episodic / Procedural / Working 四层记忆中召回相关片段。</p>
 *
 * <p>召回策略：</p>
 * <ul>
 *   <li>Semantic：从 MySQL 按用户召回，做关键词相似度过滤</li>
 *   <li>Episodic：从 MySQL 按用户+任务类型召回，结合目标相似度与质量评分排序</li>
 *   <li>Procedural：从全局 Redis 读取程序模板，按 task_type 过滤</li>
 *   <li>Working：从当前 Craft Redis 读取依赖步骤输出</li>
 * </ul>
 *
 * <p>多路结果使用 RRF（Reciprocal Rank Fusion）融合，返回 Top-K 文本片段。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MemoryRecallService {

    private final SharedMemoryBus sharedMemoryBus;
    private final SemanticMemoryService semanticMemoryService;
    private final EpisodicMemoryService episodicMemoryService;

    /** 默认召回 Top-K */
    private static final int DEFAULT_TOP_K = 5;
    /** RRF 融合常数 K */
    private static final int RRF_K = 60;
    /** 每路召回候选数 */
    private static final int PER_SOURCE_LIMIT = DEFAULT_TOP_K * 3;

    /**
     * 步骤级多路召回，供 SwarmOrchestrator 使用。
     */
    public List<String> recall(String craftId, String goal, CraftTask.Step step, List<String> keywords) {
        return recall(craftId, null, null, goal, step, keywords, DEFAULT_TOP_K);
    }

    /**
     * 用户级长期记忆召回，供 CraftEngine Observe 阶段使用。
     */
    public List<String> recallUserMemory(Long userId, String goal, List<Long> kbIds) {
        return recall(null, userId, null, goal, null, keywordsFromKbIds(kbIds), DEFAULT_TOP_K);
    }

    /**
     * 通用多路召回入口。
     *
     * @param craftId   Craft ID，为空时不读取 Working Memory
     * @param userId    用户ID，为空时不读取用户级 Semantic/Episodic
     * @param taskType  任务类型过滤
     * @param goal      目标文本
     * @param step      当前步骤
     * @param keywords  额外关键词
     * @param topK      返回条数
     */
    public List<String> recall(String craftId, Long userId, String taskType,
                               String goal, CraftTask.Step step, List<String> keywords, int topK) {
        Set<String> queryTerms = extractTerms(goal, step, keywords);

        List<MemoryFragment> semantic = recallSemantic(userId, queryTerms);
        List<MemoryFragment> episodic = recallEpisodic(userId, taskType, queryTerms);
        List<MemoryFragment> procedural = recallProcedural(step != null ? step.getId() : null, taskType, queryTerms);
        List<MemoryFragment> working = recallWorking(craftId, queryTerms);

        List<MemoryFragment> fused = fuseByRrf(topK, semantic, episodic, procedural, working);
        log.debug("[MemoryRecallService] 多路召回: craftId={}, semantic={}, episodic={}, procedural={}, working={}, fused={}",
                craftId, semantic.size(), episodic.size(), procedural.size(), working.size(), fused.size());
        return fused.stream().map(MemoryFragment::text).toList();
    }

    /**
     * 保存步骤执行经验到 Episodic Memory。
     */
    public void saveEpisode(Long userId, String craftId, String taskType,
                            CraftTask.Step step, String resultSummary, boolean success,
                            Double qualityScore) {
        episodicMemoryService.saveEpisode(userId, craftId, taskType, step, resultSummary, success, qualityScore);
    }

    /**
     * 保存 Craft 级经验到 Episodic Memory。
     */
    public void saveEpisode(Long userId, String craftId, String taskType,
                            String goal, String contextSummary, String resultSummary,
                            boolean success, Double qualityScore) {
        episodicMemoryService.saveEpisode(userId, craftId, taskType, goal, contextSummary, resultSummary, success, qualityScore);
    }

    /**
     * 保存语义事实。
     */
    public SemanticMemory storeSemanticFact(Long userId, String craftId, String category,
                                            String content, String sourceType, double weight) {
        return semanticMemoryService.storeFact(userId, craftId, category, content, sourceType, weight);
    }

    // ==================== 各路召回实现 ====================

    private List<MemoryFragment> recallSemantic(Long userId, Set<String> queryTerms) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<SemanticMemory> memories = semanticMemoryService.recallByUser(userId, null, PER_SOURCE_LIMIT);
        return memories.stream()
                .map(m -> MemoryFragment.of(m.getMemoryId(), SharedMemoryBus.MemoryScope.SEMANTIC,
                        m.getContent(), keywordScore(queryTerms, tokenize(m.getContent())),
                        m.getWeight() != null ? m.getWeight().doubleValue() : 1.0))
                .filter(f -> f.keywordScore() > 0 || queryTerms.isEmpty())
                .sorted(Comparator.comparingDouble(MemoryFragment::score).reversed())
                .limit(PER_SOURCE_LIMIT)
                .toList();
    }

    private List<MemoryFragment> recallEpisodic(Long userId, String taskType, Set<String> queryTerms) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<EpisodicMemory> episodes = episodicMemoryService.recallByUser(userId, taskType, PER_SOURCE_LIMIT);
        return episodes.stream()
                .map(e -> {
                    String text = String.join(" ",
                            nullToEmpty(e.getGoal()),
                            nullToEmpty(e.getContextSummary()),
                            nullToEmpty(e.getResultSummary()));
                    double quality = e.getQualityScore() != null ? e.getQualityScore().doubleValue() : 0.5;
                    double successBoost = Integer.valueOf(1).equals(e.getSuccess()) ? 1.2 : 0.8;
                    double weight = (quality + 0.5) * successBoost;
                    return MemoryFragment.of(e.getEpisodeId(), SharedMemoryBus.MemoryScope.EPISODIC,
                            text.trim(), keywordScore(queryTerms, tokenize(text)), weight);
                })
                .filter(f -> f.keywordScore() > 0 || queryTerms.isEmpty())
                .sorted(Comparator.comparingDouble(MemoryFragment::score).reversed())
                .limit(PER_SOURCE_LIMIT)
                .toList();
    }

    private List<MemoryFragment> recallProcedural(String stepId, String taskType, Set<String> queryTerms) {
        Map<String, Object> global = sharedMemoryBus.readGlobalProceduralMemory();
        if (global.isEmpty()) {
            return Collections.emptyList();
        }
        return global.entrySet().stream()
                .filter(e -> matchesTaskType(e.getKey(), taskType))
                .map(e -> MemoryFragment.of(e.getKey(), SharedMemoryBus.MemoryScope.PROCEDURAL,
                        memoryToText(e.getValue()), keywordScore(queryTerms, tokenize(memoryToText(e.getValue()))), 1.2))
                .filter(f -> f.keywordScore() > 0 || queryTerms.isEmpty())
                .sorted(Comparator.comparingDouble(MemoryFragment::score).reversed())
                .limit(PER_SOURCE_LIMIT)
                .toList();
    }

    private List<MemoryFragment> recallWorking(String craftId, Set<String> queryTerms) {
        if (!StringUtils.hasText(craftId)) {
            return Collections.emptyList();
        }
        Map<String, Object> working = sharedMemoryBus.readAll(craftId, SharedMemoryBus.MemoryScope.WORKING);
        return working.entrySet().stream()
                .map(e -> MemoryFragment.of(e.getKey(), SharedMemoryBus.MemoryScope.WORKING,
                        memoryToText(e.getValue()), keywordScore(queryTerms, tokenize(memoryToText(e.getValue()))), 1.0))
                .filter(f -> f.keywordScore() > 0 || queryTerms.isEmpty())
                .sorted(Comparator.comparingDouble(MemoryFragment::score).reversed())
                .limit(PER_SOURCE_LIMIT)
                .toList();
    }

    // ==================== RRF 融合 ====================

    @SafeVarargs
    private List<MemoryFragment> fuseByRrf(int topK, List<MemoryFragment>... sources) {
        Map<String, Double> rrfScores = new HashMap<>();
        Map<String, MemoryFragment> fragmentMap = new HashMap<>();

        for (List<MemoryFragment> source : sources) {
            for (int i = 0; i < source.size(); i++) {
                MemoryFragment fragment = source.get(i);
                String key = fragment.scope() + ":" + fragment.id();
                rrfScores.merge(key, 1.0 / (RRF_K + i + 1), Double::sum);
                fragmentMap.putIfAbsent(key, fragment);
            }
        }

        return rrfScores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(topK)
                .map(e -> {
                    MemoryFragment original = fragmentMap.get(e.getKey());
                    return new MemoryFragment(original.id(), original.scope(), original.text(),
                            e.getValue(), original.keywordScore(), original.vectorScore(), original.weight(),
                            original.createdAt());
                })
                .toList();
    }

    // ==================== 工具方法 ====================

    private double keywordScore(Set<String> queryTerms, Set<String> memoryTerms) {
        if (queryTerms.isEmpty()) {
            return 1.0;
        }
        if (memoryTerms.isEmpty()) {
            return 0.0;
        }
        long hits = queryTerms.stream().filter(memoryTerms::contains).count();
        return hits / (double) queryTerms.size();
    }

    private boolean matchesTaskType(String key, String taskType) {
        if (!StringUtils.hasText(taskType)) {
            return true;
        }
        return key.toLowerCase().contains(taskType.toLowerCase());
    }

    private boolean isChineseChar(String token) {
        return token.length() == 1 && token.charAt(0) >= '\u4e00' && token.charAt(0) <= '\u9fa5';
    }

    private Set<String> extractTerms(String goal, CraftTask.Step step, List<String> keywords) {
        Set<String> terms = new HashSet<>();
        if (StringUtils.hasText(goal)) {
            terms.addAll(tokenize(goal));
        }
        if (step != null) {
            if (StringUtils.hasText(step.getName())) {
                terms.addAll(tokenize(step.getName()));
            }
            if (StringUtils.hasText(step.getDescription())) {
                terms.addAll(tokenize(step.getDescription()));
            }
            if (step.getTools() != null) {
                step.getTools().forEach(t -> terms.addAll(tokenize(t)));
            }
        }
        if (keywords != null) {
            keywords.forEach(k -> terms.addAll(tokenize(k)));
        }
        return terms.stream()
                .filter(t -> t.length() >= 2 || isChineseChar(t))
                .collect(Collectors.toSet());
    }

    private Set<String> tokenize(String text) {
        return MemoryTokenizer.tokenize(text);
    }

    private String memoryToText(Object value) {
        if (value == null) return "";
        if (value instanceof Map<?, ?> map) {
            Object text = map.get("text");
            if (text != null) return text.toString();
            return map.values().stream()
                    .map(Object::toString)
                    .collect(Collectors.joining(" "));
        }
        return value.toString();
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text;
    }

    private List<String> keywordsFromKbIds(List<Long> kbIds) {
        if (kbIds == null || kbIds.isEmpty()) {
            return Collections.emptyList();
        }
        return kbIds.stream().map(String::valueOf).toList();
    }
}

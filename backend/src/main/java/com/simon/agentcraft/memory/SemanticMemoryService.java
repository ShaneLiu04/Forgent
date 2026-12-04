package com.simon.agentcraft.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.SemanticMemory;
import com.simon.agentcraft.mapper.SemanticMemoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 语义记忆服务。
 *
 * <p>管理跨 Craft、跨会话的结构化事实与偏好，支持按用户/类别查询。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SemanticMemoryService {

    private final SemanticMemoryMapper semanticMemoryMapper;

    /**
     * 保存语义记忆。
     *
     * @param userId     用户ID，NULL 表示公共知识
     * @param craftId    来源 Craft
     * @param category   类别：fact / preference / constraint
     * @param content    内容
     * @param sourceType 来源类型
     * @param weight     置信度
     * @return 保存后的记忆实体
     */
    public SemanticMemory storeFact(Long userId, String craftId, String category,
                                    String content, String sourceType, double weight) {
        if (!StringUtils.hasText(content)) {
            return null;
        }

        SemanticMemory memory = new SemanticMemory();
        memory.setMemoryId("sm_" + UUID.randomUUID().toString().replace("-", ""));
        memory.setUserId(userId);
        memory.setCraftId(craftId);
        memory.setCategory(StringUtils.hasText(category) ? category : "fact");
        memory.setContent(content.trim());
        memory.setSourceType(StringUtils.hasText(sourceType) ? sourceType : "extraction");
        memory.setWeight(BigDecimal.valueOf(Math.max(0.0, Math.min(1.0, weight))));
        memory.setStatus("ACTIVE");
        memory.setDeleted(0);
        memory.setCreateTime(LocalDateTime.now());
        memory.setUpdateTime(LocalDateTime.now());

        semanticMemoryMapper.insert(memory);
        log.info("[SemanticMemoryService] 保存语义记忆: userId={}, category={}, content={}",
                userId, memory.getCategory(), truncate(memory.getContent(), 80));
        return memory;
    }

    /**
     * 按用户召回语义记忆。
     */
    public List<SemanticMemory> recallByUser(Long userId, String category, int limit) {
        return semanticMemoryMapper.recallByUserAndCategory(userId, category, limit);
    }

    /**
     * 按用户与关键词过滤召回（在数据库召回后做本地过滤）。
     */
    public List<SemanticMemory> recallByGoal(Long userId, String goal, int limit) {
        List<SemanticMemory> candidates = recallByUser(userId, null, limit * 3);
        if (!StringUtils.hasText(goal) || candidates.isEmpty()) {
            return candidates.stream().limit(limit).toList();
        }

        Set<String> queryTerms = tokenize(goal);
        return candidates.stream()
                .filter(m -> queryTerms.isEmpty() || overlapScore(queryTerms, tokenize(m.getContent())) > 0)
                .sorted((a, b) -> Double.compare(score(b, queryTerms), score(a, queryTerms)))
                .limit(limit)
                .toList();
    }

    /**
     * 归档记忆。
     */
    public void archive(String memoryId) {
        SemanticMemory memory = semanticMemoryMapper.selectOne(
                new LambdaQueryWrapper<SemanticMemory>().eq(SemanticMemory::getMemoryId, memoryId));
        if (memory == null) {
            return;
        }
        memory.setStatus("ARCHIVED");
        memory.setUpdateTime(LocalDateTime.now());
        semanticMemoryMapper.updateById(memory);
    }

    private double score(SemanticMemory memory, Set<String> queryTerms) {
        if (queryTerms.isEmpty()) {
            return memory.getWeight() != null ? memory.getWeight().doubleValue() : 1.0;
        }
        double overlap = overlapScore(queryTerms, tokenize(memory.getContent()));
        double weight = memory.getWeight() != null ? memory.getWeight().doubleValue() : 1.0;
        return overlap * weight;
    }

    private double overlapScore(Set<String> queryTerms, Set<String> memoryTerms) {
        if (queryTerms.isEmpty() || memoryTerms.isEmpty()) {
            return 0.0;
        }
        long hits = queryTerms.stream().filter(memoryTerms::contains).count();
        return hits / (double) queryTerms.size();
    }

    private Set<String> tokenize(String text) {
        return MemoryTokenizer.tokenize(text);
    }

    private String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) return text;
        return text.substring(0, maxLen) + "...";
    }
}

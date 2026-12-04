package com.simon.agentcraft.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.entity.McpToolRegistry;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.mapper.McpToolRegistryMapper;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.service.StatsService;
import com.simon.agentcraft.service.rag.ChineseTextTokenizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static java.math.RoundingMode.HALF_UP;

/**
 * 数据统计服务实现
 * 基于 MySQL 真实聚合查询，仪表盘数据不再使用 mock。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    private final SysUserMapper userMapper;
    private final QaMessageMapper qaMessageMapper;
    private final QaConversationMapper qaConversationMapper;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KbKnowledgeBaseMapper kbKnowledgeBaseMapper;
    private final McpToolRegistryMapper mcpToolRegistryMapper;
    private final ChineseTextTokenizer tokenizer;

    @Override
    public Map<String, Object> getDashboard(String timeRange) {
        Map<String, Object> result = new LinkedHashMap<>();

        LocalDateTime startTime = getStartTime(timeRange);
        int trendDays = switch (timeRange) {
            case "today" -> 1;
            case "month" -> 30;
            default -> 7; // week
        };

        // ===== 核心指标卡 =====
        long totalUsers = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getDeleted, 0));
        long totalConversations = qaConversationMapper.selectCount(
                new LambdaQueryWrapper<QaConversation>().eq(QaConversation::getDeleted, 0));
        long totalMessages = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>().eq(QaMessage::getRole, "user"));
        long totalKnowledge = knowledgeBaseMapper.selectCount(
                new LambdaQueryWrapper<com.simon.agentcraft.entity.KnowledgeBase>()
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getDeleted, 0)
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getStatus, "ready"));

        long periodMessages = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "user")
                        .ge(QaMessage::getCreateTime, startTime));

        result.put("totalUsers", totalUsers);
        result.put("totalConversations", totalConversations);
        result.put("totalMessages", totalMessages);
        result.put("totalKnowledge", totalKnowledge);
        result.put("periodMessages", periodMessages);

        // ===== 核心指标环比 =====
        result.put("trends", buildTrends(startTime, periodMessages));

        // ===== 近 N 天问答趋势 =====
        result.put("dailyTrend", getTrend(trendDays));

        // ===== 工具调用分布 =====
        result.put("toolDistribution", getToolDistribution());

        // ===== 热门知识库 =====
        result.put("hotKb", getHotKb());

        // ===== 知识库分类分布 =====
        result.put("categoryDistribution", buildCategoryDistribution());

        // ===== 兜底率统计 =====
        result.put("fallbackStats", buildFallbackStats(startTime));

        // ===== 反馈统计 =====
        result.put("feedbackStats", buildFeedbackStats(startTime));

        // ===== 热门问题关键词（基于真实用户消息分词）=====
        result.put("hotKeywords", buildHotKeywords());

        return result;
    }

    // ==================== 私有方法 ====================

    private LocalDateTime getStartTime(String timeRange) {
        return switch (timeRange) {
            case "week" -> LocalDateTime.now().minusDays(7);
            case "month" -> LocalDateTime.now().minusDays(30);
            default -> LocalDate.now().atStartOfDay();
        };
    }

    /** 计算四个核心指标的环比（当前周期 vs 上一个等长周期） */
    private Map<String, Integer> buildTrends(LocalDateTime startTime, long periodMessages) {
        LocalDateTime now = LocalDateTime.now();
        long periodSeconds = java.time.Duration.between(startTime, now).getSeconds();
        if (periodSeconds <= 0) {
            periodSeconds = 1;
        }
        LocalDateTime previousStart = now.minusSeconds(periodSeconds * 2);
        LocalDateTime previousEnd = startTime;

        long previousMessages = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "user")
                        .ge(QaMessage::getCreateTime, previousStart)
                        .lt(QaMessage::getCreateTime, previousEnd));

        long currentUsers = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getDeleted, 0)
                        .ge(SysUser::getCreateTime, startTime));
        long previousUsers = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getDeleted, 0)
                        .ge(SysUser::getCreateTime, previousStart)
                        .lt(SysUser::getCreateTime, startTime));

        long currentKb = knowledgeBaseMapper.selectCount(
                new LambdaQueryWrapper<com.simon.agentcraft.entity.KnowledgeBase>()
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getDeleted, 0)
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getStatus, "ready")
                        .ge(com.simon.agentcraft.entity.KnowledgeBase::getCreateTime, startTime));
        long previousKb = knowledgeBaseMapper.selectCount(
                new LambdaQueryWrapper<com.simon.agentcraft.entity.KnowledgeBase>()
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getDeleted, 0)
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getStatus, "ready")
                        .ge(com.simon.agentcraft.entity.KnowledgeBase::getCreateTime, previousStart)
                        .lt(com.simon.agentcraft.entity.KnowledgeBase::getCreateTime, startTime));

        Map<String, Integer> trends = new LinkedHashMap<>();
        trends.put("totalMessages", calculateTrend(periodMessages, previousMessages));
        trends.put("totalKnowledge", calculateTrend(currentKb, previousKb));
        trends.put("totalUsers", calculateTrend(currentUsers, previousUsers));
        trends.put("periodMessages", calculateTrend(periodMessages, previousMessages));
        return trends;
    }

    private int calculateTrend(long current, long previous) {
        if (previous == 0) {
            return current > 0 ? 100 : 0;
        }
        return (int) Math.round((current - previous) * 100.0 / previous);
    }

    @Override
    public List<Map<String, Object>> getTrend(int days) {
        List<Map<String, Object>> trend = new ArrayList<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        LocalDateTime endTime = LocalDate.now().plusDays(1).atStartOfDay();
        LocalDateTime startTime = LocalDate.now().minusDays(days - 1).atStartOfDay();

        List<QaMessage> messages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "user")
                        .ge(QaMessage::getCreateTime, startTime)
                        .lt(QaMessage::getCreateTime, endTime)
                        .select(QaMessage::getCreateTime));

        Map<String, Long> countByDate = messages.stream()
                .filter(m -> m.getCreateTime() != null)
                .collect(Collectors.groupingBy(
                        m -> m.getCreateTime().format(fmt),
                        Collectors.counting()));

        for (int i = days - 1; i >= 0; i--) {
            String date = LocalDate.now().minusDays(i).format(fmt);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date);
            item.put("count", countByDate.getOrDefault(date, 0L));
            trend.add(item);
        }
        return trend;
    }

    @Override
    public List<Map<String, Object>> getToolDistribution() {
        List<McpToolRegistry> tools = mcpToolRegistryMapper.selectList(null);
        long totalCalls = tools.stream()
                .mapToLong(t -> t.getCallCount() != null ? t.getCallCount() : 0L)
                .sum();

        return tools.stream()
                .map(t -> {
                    long callCount = t.getCallCount() != null ? t.getCallCount() : 0L;
                    double percentage = totalCalls > 0
                            ? Math.round(callCount * 10000.0 / totalCalls) / 100.0
                            : 0.0;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", t.getName());
                    item.put("value", callCount);
                    item.put("percentage", percentage);
                    item.put("status", t.getStatus());
                    return item;
                })
                .sorted(Comparator.comparingLong(m -> -((Long) m.get("value"))))
                .collect(Collectors.toList());
    }

    @Override
    public List<Map<String, Object>> getHotKb() {
        // 限制时间窗口，避免全量加载历史消息
        LocalDateTime since = LocalDateTime.now().minusDays(30);
        List<QaMessage> assistantMessages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "assistant")
                        .isNotNull(QaMessage::getSources)
                        .ge(QaMessage::getCreateTime, since)
                        .select(QaMessage::getSources));

        Map<Long, Long> kbQueryCount = new LinkedHashMap<>();
        for (QaMessage msg : assistantMessages) {
            String sourcesJson = msg.getSources();
            if (sourcesJson == null || sourcesJson.isBlank()) continue;
            try {
                com.alibaba.fastjson2.JSONArray sources =
                        com.alibaba.fastjson2.JSON.parseArray(sourcesJson);
                if (sources == null) continue;
                for (int i = 0; i < sources.size(); i++) {
                    com.alibaba.fastjson2.JSONObject s = sources.getJSONObject(i);
                    Long kbId = s.getLong("kbId");
                    if (kbId != null) {
                        kbQueryCount.merge(kbId, 1L, Long::sum);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (kbQueryCount.isEmpty()) {
            List<KbKnowledgeBase> kbList = kbKnowledgeBaseMapper.selectList(
                    new LambdaQueryWrapper<KbKnowledgeBase>()
                            .eq(KbKnowledgeBase::getDeleted, 0)
                            .orderByDesc(KbKnowledgeBase::getCreateTime)
                            .last("LIMIT 10"));
            return kbList.stream().map(kb -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("kbId", kb.getId());
                item.put("kbName", kb.getName());
                item.put("queryCount", 0);
                item.put("status", kb.getStatus());
                return item;
            }).collect(Collectors.toList());
        }

        Set<Long> kbIds = kbQueryCount.keySet();
        List<KbKnowledgeBase> kbList = kbKnowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KbKnowledgeBase>()
                        .in(KbKnowledgeBase::getId, kbIds)
                        .select(KbKnowledgeBase::getId, KbKnowledgeBase::getName, KbKnowledgeBase::getStatus));
        Map<Long, KbKnowledgeBase> kbMap = kbList.stream()
                .collect(Collectors.toMap(KbKnowledgeBase::getId, kb -> kb));

        return kbQueryCount.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(10)
                .map(entry -> {
                    KbKnowledgeBase kb = kbMap.get(entry.getKey());
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("kbId", entry.getKey());
                    item.put("kbName", kb != null ? kb.getName() : "未知");
                    item.put("queryCount", entry.getValue());
                    item.put("status", kb != null ? kb.getStatus() : null);
                    return item;
                })
                .collect(Collectors.toList());
    }

    /** 知识库分类饼图 */
    private List<Map<String, Object>> buildCategoryDistribution() {
        List<com.simon.agentcraft.entity.KnowledgeBase> kbList = knowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<com.simon.agentcraft.entity.KnowledgeBase>()
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getDeleted, 0)
                        .eq(com.simon.agentcraft.entity.KnowledgeBase::getStatus, "ready")
                        .select(com.simon.agentcraft.entity.KnowledgeBase::getCategory,
                                com.simon.agentcraft.entity.KnowledgeBase::getChunkCount));

        Map<String, Long> categoryMap = new LinkedHashMap<>();
        for (com.simon.agentcraft.entity.KnowledgeBase kb : kbList) {
            categoryMap.merge(kb.getCategory(), (long) (kb.getChunkCount() != null ? kb.getChunkCount() : 0), Long::sum);
        }

        Map<String, String> labelMap = Map.of(
                "tech", "技术", "law", "法律", "product", "产品",
                "finance", "财务", "operations", "运营", "general", "综合");
        List<Map<String, Object>> result = new ArrayList<>();
        categoryMap.forEach((k, v) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", labelMap.getOrDefault(k, k));
            item.put("value", v);
            result.add(item);
        });
        return result;
    }

    @Override
    public Map<String, Object> getResponseTimeStats() {
        // 查询所有有 responseTime 的 assistant 消息
        List<QaMessage> messages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "assistant")
                        .isNotNull(QaMessage::getResponseTime)
                        .select(QaMessage::getResponseTime, QaMessage::getCreateTime));

        if (messages.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("avgResponseTimeMs", 0);
            empty.put("minResponseTimeMs", 0);
            empty.put("maxResponseTimeMs", 0);
            empty.put("sampleCount", 0);
            return empty;
        }

        IntSummaryStatistics stats = messages.stream()
                .filter(m -> m.getResponseTime() != null)
                .mapToInt(QaMessage::getResponseTime)
                .summaryStatistics();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("avgResponseTimeMs", Math.round(stats.getAverage()));
        result.put("minResponseTimeMs", stats.getMin());
        result.put("maxResponseTimeMs", stats.getMax());
        result.put("sampleCount", stats.getCount());
        return result;
    }

    /** 兜底率统计：直接使用 qa_message.is_fallback 标记 */
    private Map<String, Object> buildFallbackStats(LocalDateTime startTime) {
        long total = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "assistant")
                        .ge(QaMessage::getCreateTime, startTime));

        long fallback = 0;
        if (total > 0) {
            fallback = qaMessageMapper.selectCount(
                    new LambdaQueryWrapper<QaMessage>()
                            .eq(QaMessage::getRole, "assistant")
                            .ge(QaMessage::getCreateTime, startTime)
                            .eq(QaMessage::getIsFallback, 1));
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", total);
        stats.put("fallback", fallback);
        stats.put("normal", total - fallback);
        stats.put("fallbackRate", total > 0 ? String.format("%.1f%%", fallback * 100.0 / total) : "0.0%");
        return stats;
    }

    /** 反馈统计 */
    private Map<String, Object> buildFeedbackStats(LocalDateTime startTime) {
        long useful = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getFeedback, 1)
                        .ge(QaMessage::getCreateTime, startTime));
        long useless = qaMessageMapper.selectCount(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getFeedback, -1)
                        .ge(QaMessage::getCreateTime, startTime));
        long total = useful + useless;

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("useful", useful);
        stats.put("useless", useless);
        stats.put("satisfactionRate", total > 0 ? String.format("%.1f%%", useful * 100.0 / total) : "0.0%");
        return stats;
    }

    /** 热门关键词：基于最近 100 条用户消息分词后统计 */
    private List<Map<String, Object>> buildHotKeywords() {
        List<QaMessage> recentMessages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getRole, "user")
                        .orderByDesc(QaMessage::getCreateTime)
                        .last("LIMIT 100"));

        Map<String, Integer> wordCount = new HashMap<>();
        for (QaMessage msg : recentMessages) {
            if (msg.getContent() == null) continue;
            List<String> tokens = tokenizer.tokenizeDistinct(msg.getContent());
            for (String token : tokens) {
                wordCount.merge(token, 1, Integer::sum);
            }
        }

        return wordCount.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(15)
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", e.getKey());
                    item.put("value", e.getValue());
                    return item;
                })
                .collect(Collectors.toList());
    }
}

package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.SemanticMemory;
import com.simon.agentcraft.entity.studio.CustomAgent;
import com.simon.agentcraft.entity.studio.GeneratedOutput;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.entity.vo.studio.GrowthProfileVO;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.mapper.CustomAgentMapper;
import com.simon.agentcraft.mapper.GeneratedOutputMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.mapper.NoteMapper;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.mapper.SkillMapper;
import com.simon.agentcraft.memory.SemanticMemoryService;
import com.simon.agentcraft.service.rag.ChineseTextTokenizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 个人成长画像：从用户自己的问答、Craft、反馈、笔记与产出统计关注主题、活跃度、偏好格式与知识缺口，
 * 可选地调用模型生成解读，并把画像写入语义记忆供 Craft 召回。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GrowthProfileService {

    public static final String MEMORY_CATEGORY = "user_profile";
    private static final int MAX_QUESTIONS = 2000;
    private static final int TOP_TOPICS = 12;
    private static final int MAX_GAPS = 6;

    private static final Set<String> STOPWORDS = Set.of(
            "什么", "怎么", "如何", "为什么", "一个", "这个", "那个", "可以", "是否", "我们", "你们", "他们",
            "以及", "还有", "进行", "需要", "一下", "请问", "帮我", "给我", "告诉", "哪些", "多少", "有没有",
            "是不是", "能否", "关于", "的话", "如果", "应该", "时候", "问题", "怎样", "介绍", "说明", "生成",
            "确认", "计划", "然后", "现在", "目前", "没有", "已经", "这些", "那些", "所有", "就是", "或者",
            "the", "and", "what", "how", "why", "for", "with", "is", "are", "to", "of", "in", "on");

    private static final Map<String, Pattern> FORMAT_PATTERNS = new LinkedHashMap<>();

    static {
        FORMAT_PATTERNS.put("表格", Pattern.compile("表格|table", Pattern.CASE_INSENSITIVE));
        FORMAT_PATTERNS.put("步骤清单", Pattern.compile("步骤|清单|列表|流程|checklist", Pattern.CASE_INSENSITIVE));
        FORMAT_PATTERNS.put("代码", Pattern.compile("代码|code|sql|java|python|脚本|函数", Pattern.CASE_INSENSITIVE));
        FORMAT_PATTERNS.put("总结摘要", Pattern.compile("总结|概括|摘要|要点|tl;?dr", Pattern.CASE_INSENSITIVE));
        FORMAT_PATTERNS.put("对比分析", Pattern.compile("对比|比较|区别|差异|\\bvs\\b|优缺点", Pattern.CASE_INSENSITIVE));
        FORMAT_PATTERNS.put("报告文档", Pattern.compile("报告|文档|方案|周报|纪要", Pattern.CASE_INSENSITIVE));
    }

    private final QaConversationMapper conversationMapper;
    private final QaMessageMapper messageMapper;
    private final CraftMapper craftMapper;
    private final NoteMapper noteMapper;
    private final GeneratedOutputMapper outputMapper;
    private final CustomAgentMapper agentMapper;
    private final SkillMapper skillMapper;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final ChineseTextTokenizer tokenizer;
    private final SemanticMemoryService semanticMemoryService;
    private final StudioAiSupport ai;

    public GrowthProfileVO profile(Long userId, int requestedDays) {
        int days = Math.max(7, Math.min(180, requestedDays));
        LocalDate today = LocalDate.now();
        LocalDateTime since = today.minusDays(days - 1L).atStartOfDay();

        GrowthProfileVO vo = new GrowthProfileVO();
        vo.setDays(days);
        vo.setGeneratedAt(LocalDateTime.now());

        List<QaConversation> conversations = conversationMapper.selectList(new LambdaQueryWrapper<QaConversation>()
                        .select(QaConversation::getId, QaConversation::getKbIds, QaConversation::getCreateTime,
                                QaConversation::getLastActive)
                        .eq(QaConversation::getUserId, userId))
                .stream()
                .filter(c -> after(c.getLastActive(), since) || after(c.getCreateTime(), since))
                .toList();
        List<Long> convIds = conversations.stream().map(QaConversation::getId).toList();

        List<QaMessage> questions = convIds.isEmpty() ? List.of() : messageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .select(QaMessage::getId, QaMessage::getConversationId, QaMessage::getContent,
                                QaMessage::getCreateTime)
                        .in(QaMessage::getConversationId, convIds)
                        .eq(QaMessage::getRole, "user")
                        .ge(QaMessage::getCreateTime, since)
                        .orderByDesc(QaMessage::getCreateTime)
                        .last("LIMIT " + MAX_QUESTIONS));
        List<QaMessage> answers = convIds.isEmpty() ? List.of() : messageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .select(QaMessage::getId, QaMessage::getConversationId, QaMessage::getIsFallback,
                                QaMessage::getFeedback, QaMessage::getCreateTime)
                        .in(QaMessage::getConversationId, convIds)
                        .eq(QaMessage::getRole, "assistant")
                        .ge(QaMessage::getCreateTime, since));
        List<Craft> crafts = craftMapper.selectList(new LambdaQueryWrapper<Craft>()
                .select(Craft::getId, Craft::getGoal, Craft::getStatus, Craft::getUserRating, Craft::getKbIds,
                        Craft::getCreateTime)
                .eq(Craft::getUserId, userId)
                .ge(Craft::getCreateTime, since));

        GrowthProfileVO.Totals totals = vo.getTotals();
        totals.setQuestions(questions.size());
        totals.setConversations(conversations.size());
        totals.setCrafts(crafts.size());
        totals.setCraftsCompleted((int) crafts.stream().filter(c -> "COMPLETED".equals(c.getStatus())).count());
        totals.setNotes(count(noteMapper.selectCount(new LambdaQueryWrapper<Note>().eq(Note::getUserId, userId))));
        totals.setOutputs(count(outputMapper.selectCount(
                new LambdaQueryWrapper<GeneratedOutput>().eq(GeneratedOutput::getUserId, userId))));
        totals.setAgents(count(agentMapper.selectCount(
                new LambdaQueryWrapper<CustomAgent>().eq(CustomAgent::getUserId, userId))));
        totals.setSkills(count(skillMapper.selectCount(
                new LambdaQueryWrapper<Skill>().eq(Skill::getUserId, userId).eq(Skill::getBuiltin, 0))));

        fillActivity(vo, today, days, questions, crafts);

        List<String> texts = new ArrayList<>();
        questions.forEach(q -> texts.add(q.getContent()));
        crafts.forEach(c -> texts.add(c.getGoal()));
        vo.setTopics(topTopics(texts));
        vo.setFormats(formatPreferences(texts));
        vo.setKnowledgeBases(kbUsage(conversations, crafts));
        fillQuality(vo, answers, crafts);
        vo.setGaps(gaps(questions, answers));
        return vo;
    }

    /** 调用模型把画像解读成可执行的建议（Markdown）。 */
    public String insight(Long userId, int days) {
        GrowthProfileVO p = profile(userId, days);
        requireData(p);
        String system = """
                你是 Forgent 的学习与效率教练。根据用户的使用画像给出简洁、具体、可执行的建议，输出 Markdown，包含三节：
                ## 你最近在关注什么
                ## 知识缺口与建议（针对知识库未覆盖或被点踩的问题，建议补充哪些资料）
                ## 下一步可以尝试
                每节 2-4 条要点，不要复述原始数字，不要编造画像中没有的信息。""";
        return ai.complete(system, describe(p));
    }

    /** 把画像摘要写入语义记忆（旧的画像记忆归档），Craft 规划时会按关键词召回。 */
    public Map<String, Object> syncMemory(Long userId, int days) {
        GrowthProfileVO p = profile(userId, days);
        requireData(p);
        String content = memoryText(p);
        semanticMemoryService.recallByUser(userId, MEMORY_CATEGORY, 20)
                .stream().map(SemanticMemory::getMemoryId).filter(Objects::nonNull)
                .forEach(semanticMemoryService::archive);
        SemanticMemory memory = semanticMemoryService.storeFact(userId, null, MEMORY_CATEGORY, content,
                "growth_profile", 0.9);
        log.info("[GrowthProfileService] 画像已写入语义记忆: user={}", userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("memoryId", memory == null ? null : memory.getMemoryId());
        result.put("content", content);
        return result;
    }

    // ==================== 统计 ====================

    private void fillActivity(GrowthProfileVO vo, LocalDate today, int days, List<QaMessage> questions, List<Craft> crafts) {
        Map<LocalDate, GrowthProfileVO.DayActivity> byDay = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            byDay.put(d, new GrowthProfileVO.DayActivity(d));
        }
        int[] hours = vo.getHourDistribution();
        for (QaMessage q : questions) {
            if (q.getCreateTime() == null) {
                continue;
            }
            GrowthProfileVO.DayActivity day = byDay.get(q.getCreateTime().toLocalDate());
            if (day != null) {
                day.setQuestions(day.getQuestions() + 1);
            }
            hours[q.getCreateTime().getHour()]++;
        }
        for (Craft c : crafts) {
            if (c.getCreateTime() == null) {
                continue;
            }
            GrowthProfileVO.DayActivity day = byDay.get(c.getCreateTime().toLocalDate());
            if (day != null) {
                day.setCrafts(day.getCrafts() + 1);
            }
        }
        List<GrowthProfileVO.DayActivity> activity = new ArrayList<>(byDay.values());
        vo.setActivity(activity);
        vo.setActiveDays((int) activity.stream().filter(d -> d.total() > 0).count());

        int longest = 0;
        int run = 0;
        for (GrowthProfileVO.DayActivity d : activity) {
            run = d.total() > 0 ? run + 1 : 0;
            longest = Math.max(longest, run);
        }
        int current = 0;
        for (int i = activity.size() - 1; i >= 0; i--) {
            if (activity.get(i).total() > 0) {
                current++;
            } else if (i != activity.size() - 1) {
                // 今天还没活动不打断连续天数
                break;
            }
        }
        vo.setLongestStreak(longest);
        vo.setCurrentStreak(current);
    }

    List<GrowthProfileVO.WeightedItem> topTopics(List<String> texts) {
        Map<String, Integer> counts = new HashMap<>();
        for (String text : texts) {
            if (StringUtils.isBlank(text)) {
                continue;
            }
            for (String token : tokenizer.tokenizeDistinct(text)) {
                String t = token.toLowerCase();
                if (t.length() < 2 || STOPWORDS.contains(t) || t.chars().allMatch(Character::isDigit)) {
                    continue;
                }
                counts.merge(t, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_TOPICS)
                .map(e -> new GrowthProfileVO.WeightedItem(e.getKey(), e.getValue()))
                .toList();
    }

    static List<GrowthProfileVO.WeightedItem> formatPreferences(List<String> texts) {
        List<GrowthProfileVO.WeightedItem> items = new ArrayList<>();
        FORMAT_PATTERNS.forEach((name, pattern) -> {
            int n = (int) texts.stream().filter(Objects::nonNull).filter(t -> pattern.matcher(t).find()).count();
            if (n > 0) {
                items.add(new GrowthProfileVO.WeightedItem(name, n));
            }
        });
        items.sort(Comparator.comparingInt(GrowthProfileVO.WeightedItem::getCount).reversed());
        return items;
    }

    private List<GrowthProfileVO.KbUsage> kbUsage(List<QaConversation> conversations, List<Craft> crafts) {
        Map<Long, Integer> counts = new HashMap<>();
        conversations.forEach(c -> StudioAiSupport.parseIds(c.getKbIds()).forEach(id -> counts.merge(id, 1, Integer::sum)));
        crafts.forEach(c -> StudioAiSupport.parseIds(c.getKbIds()).forEach(id -> counts.merge(id, 1, Integer::sum)));
        if (counts.isEmpty()) {
            return List.of();
        }
        List<Long> top = counts.entrySet().stream()
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
                .limit(6).map(Map.Entry::getKey).toList();
        Map<Long, String> names = knowledgeBaseMapper.selectBatchIds(top).stream()
                .collect(Collectors.toMap(KnowledgeBase::getId, kb -> StringUtils.defaultString(kb.getName()), (a, b) -> a));
        return top.stream().map(id -> {
            GrowthProfileVO.KbUsage u = new GrowthProfileVO.KbUsage();
            u.setKbId(id);
            u.setName(names.getOrDefault(id, "知识库 #" + id));
            u.setCount(counts.get(id));
            return u;
        }).toList();
    }

    private static void fillQuality(GrowthProfileVO vo, List<QaMessage> answers, List<Craft> crafts) {
        GrowthProfileVO.Quality q = vo.getQuality();
        q.setAnswers(answers.size());
        q.setLikes((int) answers.stream().filter(a -> a.getFeedback() != null && a.getFeedback() > 0).count());
        q.setDislikes((int) answers.stream().filter(a -> a.getFeedback() != null && a.getFeedback() < 0).count());
        q.setFallbacks((int) answers.stream().filter(a -> a.getIsFallback() != null && a.getIsFallback() == 1).count());
        int rated = q.getLikes() + q.getDislikes();
        q.setSatisfaction(rated == 0 ? null : Math.round(q.getLikes() * 1000.0 / rated) / 1000.0);
        crafts.stream().map(Craft::getUserRating).filter(Objects::nonNull).mapToInt(Integer::intValue)
                .average().ifPresent(avg -> q.setAvgCraftRating(Math.round(avg * 10.0) / 10.0));
    }

    /** 被兜底或被点踩的回答，回溯到同一会话中紧邻其前的用户提问。 */
    static List<GrowthProfileVO.Gap> gaps(List<QaMessage> questions, List<QaMessage> answers) {
        Map<Long, List<QaMessage>> byConv = questions.stream()
                .filter(q -> q.getCreateTime() != null)
                .collect(Collectors.groupingBy(QaMessage::getConversationId));
        byConv.values().forEach(list -> list.sort(Comparator.comparing(QaMessage::getCreateTime)));

        Map<Long, GrowthProfileVO.Gap> gaps = new LinkedHashMap<>();
        answers.stream()
                .filter(a -> a.getCreateTime() != null)
                .filter(a -> (a.getIsFallback() != null && a.getIsFallback() == 1)
                        || (a.getFeedback() != null && a.getFeedback() < 0))
                .sorted(Comparator.comparing(QaMessage::getCreateTime).reversed())
                .forEach(a -> {
                    QaMessage question = null;
                    for (QaMessage q : byConv.getOrDefault(a.getConversationId(), List.of())) {
                        if (q.getCreateTime().isAfter(a.getCreateTime())) {
                            break;
                        }
                        question = q;
                    }
                    if (question == null || gaps.containsKey(question.getId()) || gaps.size() >= MAX_GAPS) {
                        return;
                    }
                    GrowthProfileVO.Gap gap = new GrowthProfileVO.Gap();
                    gap.setQuestion(StringUtils.abbreviate(StringUtils.normalizeSpace(question.getContent()), 120));
                    gap.setReason(a.getIsFallback() != null && a.getIsFallback() == 1 ? "fallback" : "disliked");
                    gap.setTime(a.getCreateTime());
                    gaps.put(question.getId(), gap);
                });
        return new ArrayList<>(gaps.values());
    }

    // ==================== 文本 ====================

    private static void requireData(GrowthProfileVO p) {
        if (p.getTotals().getQuestions() == 0 && p.getTotals().getCrafts() == 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "这段时间还没有问答或任务记录，暂时无法生成画像");
        }
    }

    static String memoryText(GrowthProfileVO p) {
        StringBuilder sb = new StringBuilder("用户画像（近 ").append(p.getDays()).append(" 天）：");
        if (!p.getTopics().isEmpty()) {
            sb.append("常关注 ").append(join(p.getTopics(), 8)).append("；");
        }
        if (!p.getFormats().isEmpty()) {
            sb.append("偏好输出 ").append(join(p.getFormats(), 3)).append("；");
        }
        if (!p.getKnowledgeBases().isEmpty()) {
            sb.append("常用知识库 ").append(p.getKnowledgeBases().stream().limit(3)
                    .map(GrowthProfileVO.KbUsage::getName).collect(Collectors.joining("、"))).append("；");
        }
        if (!p.getGaps().isEmpty()) {
            sb.append("待补充知识：").append(p.getGaps().stream().limit(3)
                    .map(GrowthProfileVO.Gap::getQuestion).collect(Collectors.joining(" / "))).append("。");
        }
        return sb.toString();
    }

    private static String describe(GrowthProfileVO p) {
        GrowthProfileVO.Totals t = p.getTotals();
        StringBuilder sb = new StringBuilder();
        sb.append("统计周期：近 ").append(p.getDays()).append(" 天，活跃 ").append(p.getActiveDays()).append(" 天\n");
        sb.append("提问 ").append(t.getQuestions()).append(" 次，Craft 任务 ").append(t.getCrafts())
                .append(" 个（完成 ").append(t.getCraftsCompleted()).append("），笔记 ").append(t.getNotes()).append(" 篇\n");
        sb.append("关注主题：").append(join(p.getTopics(), 12)).append("\n");
        sb.append("偏好格式：").append(join(p.getFormats(), 6)).append("\n");
        GrowthProfileVO.Quality q = p.getQuality();
        sb.append("回答反馈：赞 ").append(q.getLikes()).append("，踩 ").append(q.getDislikes())
                .append("，知识库未覆盖 ").append(q.getFallbacks()).append(" 次\n");
        if (!p.getGaps().isEmpty()) {
            sb.append("未被很好回答的问题：\n");
            p.getGaps().forEach(g -> sb.append("- ").append(g.getQuestion())
                    .append("（").append("fallback".equals(g.getReason()) ? "知识库未覆盖" : "用户点踩").append("）\n"));
        }
        return sb.toString();
    }

    private static String join(List<GrowthProfileVO.WeightedItem> items, int limit) {
        return items.isEmpty() ? "无" : items.stream().limit(limit)
                .map(GrowthProfileVO.WeightedItem::getName).collect(Collectors.joining("、"));
    }

    private static boolean after(LocalDateTime time, LocalDateTime since) {
        return time != null && !time.isBefore(since);
    }

    private static int count(Long n) {
        return n == null ? 0 : n.intValue();
    }
}

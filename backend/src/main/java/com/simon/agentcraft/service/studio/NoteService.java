package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.studio.NoteDetailVO;
import com.simon.agentcraft.mapper.NoteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 笔记：Markdown 正文、标签、[[标题]] 双向链接与 AI 摘要。笔记只对创建者可见。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NoteService {

    /** [[标题]] 或 [[标题|显示文字]] */
    static final Pattern WIKI_LINK = Pattern.compile("\\[\\[([^\\[\\]|\\n]{1,200})(?:\\|[^\\[\\]\\n]{0,200})?]]");
    private static final int MAX_CONTENT = 200_000;
    private static final int SUMMARY_LENGTH = 140;

    private final NoteMapper noteMapper;
    private final StudioAiSupport ai;

    public PageVO<Note> page(Long userId, String keyword, String tag, String status, int page, int size) {
        Page<Note> p = new Page<>(page, Math.min(Math.max(size, 1), 100));
        noteMapper.selectPage(p, new LambdaQueryWrapper<Note>()
                .eq(Note::getUserId, userId)
                .eq(Note::getStatus, StringUtils.defaultIfBlank(status, "ACTIVE"))
                .like(StringUtils.isNotBlank(tag), Note::getTags, "\"" + tag + "\"")
                .and(StringUtils.isNotBlank(keyword), w -> w.like(Note::getTitle, keyword)
                        .or().like(Note::getContent, keyword))
                .orderByDesc(Note::getUpdateTime));
        p.getRecords().forEach(n -> n.setContent(null));
        return PageVO.of(p);
    }

    public Note getOwned(Long id, Long userId) {
        Note note = noteMapper.selectById(id);
        return StudioAccess.requireOwned(note, note == null ? null : note.getUserId(), userId);
    }

    public NoteDetailVO detail(Long id, Long userId) {
        Note note = getOwned(id, userId);
        NoteDetailVO vo = new NoteDetailVO();
        vo.setNote(note);

        Set<String> titles = extractLinks(note.getContent());
        if (!titles.isEmpty()) {
            Map<String, Note> byTitle = noteMapper.selectList(new LambdaQueryWrapper<Note>()
                            .eq(Note::getUserId, userId)
                            .in(Note::getTitle, titles))
                    .stream()
                    .collect(Collectors.toMap(Note::getTitle, Function.identity(), (a, b) -> a, LinkedHashMap::new));
            for (String title : titles) {
                Note target = byTitle.get(title);
                vo.getOutgoing().add(target == null
                        ? NoteDetailVO.LinkRef.of(null, title, null, null)
                        : NoteDetailVO.LinkRef.of(target.getId(), target.getTitle(), target.getSummary(), target.getUpdateTime()));
            }
        }

        String title = note.getTitle();
        noteMapper.selectList(new LambdaQueryWrapper<Note>()
                        .eq(Note::getUserId, userId)
                        .ne(Note::getId, note.getId())
                        .and(w -> w.like(Note::getContent, "[[" + title + "]]")
                                .or().like(Note::getContent, "[[" + title + "|"))
                        .orderByDesc(Note::getUpdateTime)
                        .last("LIMIT 50"))
                .stream()
                .filter(n -> extractLinks(n.getContent()).contains(title))
                .forEach(n -> vo.getBacklinks().add(
                        NoteDetailVO.LinkRef.of(n.getId(), n.getTitle(), n.getSummary(), n.getUpdateTime())));
        return vo;
    }

    @Transactional
    public Note create(Note input, Long userId) {
        Note note = new Note();
        applyEditable(note, input);
        note.setNoteKey("note-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        note.setUserId(userId);
        if (note.getStatus() == null) {
            note.setStatus("ACTIVE");
        }
        noteMapper.insert(note);
        log.info("[NoteService] 创建笔记: id={}, user={}", note.getId(), userId);
        return note;
    }

    @Transactional
    public Note update(Long id, Note input, Long userId) {
        Note note = getOwned(id, userId);
        applyEditable(note, input);
        noteMapper.updateById(note);
        return note;
    }

    @Transactional
    public void delete(Long id, Long userId) {
        getOwned(id, userId);
        noteMapper.deleteById(id);
    }

    /** 当前用户全部笔记的标签及使用次数，按次数降序。 */
    public List<Map<String, Object>> tags(Long userId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        noteMapper.selectList(new LambdaQueryWrapper<Note>()
                        .select(Note::getId, Note::getTags)
                        .eq(Note::getUserId, userId)
                        .eq(Note::getStatus, "ACTIVE"))
                .forEach(n -> StudioTags.parse(n.getTags()).forEach(t -> counts.merge(t, 1, Integer::sum)));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(e -> Map.<String, Object>of("tag", e.getKey(), "count", e.getValue()))
                .toList();
    }

    /** 调用模型重写摘要；模型不可用时抛 503，原摘要保持不变。 */
    @Transactional
    public Note summarize(Long id, Long userId) {
        Note note = getOwned(id, userId);
        if (StringUtils.isBlank(note.getContent())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "笔记内容为空，无法生成摘要");
        }
        String summary = ai.complete(
                "你是笔记助手。用不超过 100 字的中文概括笔记要点，只输出摘要本身，不要标题或引号。",
                "标题：" + note.getTitle() + "\n\n" + StringUtils.abbreviate(note.getContent(), 12000));
        note.setSummary(StringUtils.abbreviate(StringUtils.normalizeSpace(summary), 500));
        noteMapper.updateById(note);
        return note;
    }

    public static Set<String> extractLinks(String content) {
        if (StringUtils.isBlank(content)) {
            return Collections.emptySet();
        }
        Set<String> titles = new LinkedHashSet<>();
        Matcher m = WIKI_LINK.matcher(content);
        while (m.find()) {
            String t = m.group(1).trim();
            if (!t.isEmpty()) {
                titles.add(t);
            }
        }
        return titles;
    }

    /** 去掉 Markdown 标记后截取前若干字作为摘要。 */
    public static String excerpt(String markdown) {
        if (StringUtils.isBlank(markdown)) {
            return null;
        }
        String text = markdown
                .replaceAll("(?s)```.*?```", " ")
                .replaceAll("\\[\\[([^\\]|]+)(?:\\|([^\\]]+))?]]", "$1")
                .replaceAll("!?\\[([^\\]]*)]\\([^)]*\\)", "$1")
                .replaceAll("(?m)^\\s{0,3}(#{1,6}|>|[-*+]|\\d+\\.)\\s+", "")
                .replaceAll("[*_`~|]", "");
        String normalized = StringUtils.normalizeSpace(text);
        return normalized.isEmpty() ? null : StringUtils.abbreviate(normalized, SUMMARY_LENGTH);
    }

    private void applyEditable(Note target, Note src) {
        String title = StringUtils.trimToNull(src.getTitle());
        if (title == null || title.length() > 200 || title.contains("[[") || title.contains("]]")) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "标题不能为空、不超过 200 字且不能包含 [[ ]]");
        }
        if (src.getContent() != null && src.getContent().length() > MAX_CONTENT) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "笔记内容过长");
        }
        target.setTitle(title);
        target.setContent(src.getContent());
        target.setTags(StudioTags.normalize(src.getTags()));
        target.setKbReferences(StudioAiSupport.toJsonIds(StudioAiSupport.parseIds(src.getKbReferences())));
        target.setOutputReferences(StudioAiSupport.toJsonIds(StudioAiSupport.parseIds(src.getOutputReferences())));
        String summary = StringUtils.trimToNull(src.getSummary());
        target.setSummary(summary != null ? StringUtils.abbreviate(summary, 500) : excerpt(src.getContent()));
        if ("ACTIVE".equals(src.getStatus()) || "ARCHIVED".equals(src.getStatus())) {
            target.setStatus(src.getStatus());
        }
    }
}

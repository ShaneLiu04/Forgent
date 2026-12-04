package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.studio.GeneratedOutput;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.studio.Wiki;
import com.simon.agentcraft.entity.studio.WikiPage;
import com.simon.agentcraft.entity.vo.studio.WikiPageNode;
import com.simon.agentcraft.entity.vo.studio.WikiSummaryVO;
import com.simon.agentcraft.mapper.WikiMapper;
import com.simon.agentcraft.mapper.WikiPageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Wiki：把文档、笔记与产出组织成层级目录。Wiki 及其页面只对创建者可见。
 *
 * <p>页面类型：doc（自有 Markdown）、note（引用笔记）、output（引用输出成果）、link（外部链接，content 为 URL）。
 * 引用类页面在读取时实时取被引用对象的内容。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WikiService {

    private static final Set<String> PAGE_TYPES = Set.of("doc", "note", "output", "link");
    private static final int MAX_PAGES_PER_WIKI = 2000;

    private final WikiMapper wikiMapper;
    private final WikiPageMapper pageMapper;
    private final NoteService noteService;
    private final GeneratedOutputService outputService;

    // ==================== Wiki ====================

    public List<WikiSummaryVO> list(Long userId) {
        List<Wiki> wikis = wikiMapper.selectList(new LambdaQueryWrapper<Wiki>()
                .eq(Wiki::getUserId, userId)
                .orderByDesc(Wiki::getUpdateTime));
        if (wikis.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = pageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                        .select(WikiPage::getId, WikiPage::getWikiId)
                        .in(WikiPage::getWikiId, wikis.stream().map(Wiki::getId).toList()))
                .stream()
                .collect(Collectors.groupingBy(WikiPage::getWikiId, Collectors.counting()));
        return wikis.stream()
                .map(w -> WikiSummaryVO.of(w, StudioTags.parse(w.getTags()), counts.getOrDefault(w.getId(), 0L)))
                .toList();
    }

    public Wiki getOwned(Long id, Long userId) {
        Wiki wiki = wikiMapper.selectById(id);
        return StudioAccess.requireOwned(wiki, wiki == null ? null : wiki.getUserId(), userId);
    }

    @Transactional
    public Wiki create(Wiki input, Long userId) {
        Wiki wiki = new Wiki();
        applyEditable(wiki, input);
        wiki.setWikiKey("wiki-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        wiki.setUserId(userId);
        if (wiki.getStatus() == null) {
            wiki.setStatus("ACTIVE");
        }
        wikiMapper.insert(wiki);
        log.info("[WikiService] 创建 Wiki: id={}, user={}", wiki.getId(), userId);
        return wiki;
    }

    @Transactional
    public Wiki update(Long id, Wiki input, Long userId) {
        Wiki wiki = getOwned(id, userId);
        applyEditable(wiki, input);
        wikiMapper.updateById(wiki);
        return wiki;
    }

    @Transactional
    public void delete(Long id, Long userId) {
        getOwned(id, userId);
        pageMapper.delete(new LambdaQueryWrapper<WikiPage>().eq(WikiPage::getWikiId, id));
        wikiMapper.deleteById(id);
        log.info("[WikiService] 删除 Wiki 及其页面: id={}", id);
    }

    // ==================== 页面 ====================

    public List<WikiPageNode> tree(Long wikiId, Long userId) {
        getOwned(wikiId, userId);
        List<WikiPage> pages = pageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                .select(WikiPage::getId, WikiPage::getParentId, WikiPage::getTitle, WikiPage::getPageType,
                        WikiPage::getRefId, WikiPage::getSortOrder, WikiPage::getUpdateTime)
                .eq(WikiPage::getWikiId, wikiId));
        return buildTree(pages);
    }

    static List<WikiPageNode> buildTree(List<WikiPage> pages) {
        Map<Long, WikiPageNode> nodes = new HashMap<>();
        for (WikiPage p : pages) {
            WikiPageNode n = new WikiPageNode();
            n.setId(p.getId());
            n.setParentId(p.getParentId() == null ? 0L : p.getParentId());
            n.setTitle(p.getTitle());
            n.setPageType(p.getPageType());
            n.setRefId(p.getRefId());
            n.setSortOrder(p.getSortOrder() == null ? 0 : p.getSortOrder());
            n.setUpdateTime(p.getUpdateTime());
            nodes.put(p.getId(), n);
        }
        List<WikiPageNode> roots = new ArrayList<>();
        for (WikiPageNode n : nodes.values()) {
            WikiPageNode parent = nodes.get(n.getParentId());
            // 父页面已不存在的孤儿节点挂到顶层，避免整棵子树不可见
            (parent == null || parent == n ? roots : parent.getChildren()).add(n);
        }
        Comparator<WikiPageNode> order = Comparator.comparing(WikiPageNode::getSortOrder)
                .thenComparing(WikiPageNode::getId);
        Deque<List<WikiPageNode>> stack = new ArrayDeque<>();
        stack.push(roots);
        while (!stack.isEmpty()) {
            List<WikiPageNode> level = stack.pop();
            level.sort(order);
            level.forEach(n -> stack.push(n.getChildren()));
        }
        return roots;
    }

    public WikiPage getPage(Long wikiId, Long pageId, Long userId) {
        getOwned(wikiId, userId);
        WikiPage page = requirePage(wikiId, pageId);
        resolveReference(page, userId);
        return page;
    }

    @Transactional
    public WikiPage createPage(Long wikiId, WikiPage input, Long userId) {
        getOwned(wikiId, userId);
        Long count = pageMapper.selectCount(new LambdaQueryWrapper<WikiPage>().eq(WikiPage::getWikiId, wikiId));
        if (count != null && count >= MAX_PAGES_PER_WIKI) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "单个 Wiki 最多 " + MAX_PAGES_PER_WIKI + " 个页面");
        }
        long parentId = input.getParentId() == null ? 0L : input.getParentId();
        if (parentId != 0L) {
            requirePage(wikiId, parentId);
        }
        WikiPage page = new WikiPage();
        page.setWikiId(wikiId);
        page.setParentId(parentId);
        page.setUserId(userId);
        applyPageEditable(page, input, userId);
        page.setSortOrder(nextSortOrder(wikiId, parentId));
        pageMapper.insert(page);
        touch(wikiId);
        return page;
    }

    @Transactional
    public WikiPage updatePage(Long wikiId, Long pageId, WikiPage input, Long userId) {
        getOwned(wikiId, userId);
        WikiPage page = requirePage(wikiId, pageId);
        applyPageEditable(page, input, userId);
        pageMapper.updateById(page);
        touch(wikiId);
        return page;
    }

    /**
     * 移动到新的父页面（0 为顶层），并插入到同级第 position 个位置（从 0 开始，null 表示追加到末尾），
     * 同级页面随之重新编号；不允许移到自身或子孙下面。
     */
    @Transactional
    public void movePage(Long wikiId, Long pageId, Long newParentId, Integer position, Long userId) {
        getOwned(wikiId, userId);
        WikiPage page = requirePage(wikiId, pageId);
        long parentId = newParentId == null ? 0L : newParentId;
        if (parentId != 0L) {
            requirePage(wikiId, parentId);
            Map<Long, Long> parents = parentIndex(wikiId);
            Long cursor = parentId;
            Set<Long> seen = new HashSet<>();
            while (cursor != null && cursor != 0L && seen.add(cursor)) {
                if (cursor.equals(pageId)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "不能把页面移动到它自己或子页面下");
                }
                cursor = parents.get(cursor);
            }
        }
        page.setParentId(parentId);
        if (position == null) {
            page.setSortOrder(nextSortOrder(wikiId, parentId));
            pageMapper.updateById(page);
        } else {
            List<WikiPage> siblings = new ArrayList<>(pageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                            .select(WikiPage::getId, WikiPage::getSortOrder)
                            .eq(WikiPage::getWikiId, wikiId)
                            .eq(WikiPage::getParentId, parentId)
                            .ne(WikiPage::getId, pageId))
                    .stream()
                    .sorted(Comparator.comparing((WikiPage p) -> p.getSortOrder() == null ? 0 : p.getSortOrder())
                            .thenComparing(WikiPage::getId))
                    .toList());
            siblings.add(Math.min(Math.max(0, position), siblings.size()), page);
            for (int i = 0; i < siblings.size(); i++) {
                WikiPage sibling = siblings.get(i);
                if (sibling == page) {
                    page.setSortOrder(i);
                    pageMapper.updateById(page);
                } else if (!Objects.equals(sibling.getSortOrder(), i)) {
                    WikiPage patch = new WikiPage();
                    patch.setId(sibling.getId());
                    patch.setSortOrder(i);
                    pageMapper.updateById(patch);
                }
            }
        }
        touch(wikiId);
    }

    /** 删除页面及其全部子孙页面，返回删除数量。 */
    @Transactional
    public int deletePage(Long wikiId, Long pageId, Long userId) {
        getOwned(wikiId, userId);
        requirePage(wikiId, pageId);
        Map<Long, List<Long>> children = new HashMap<>();
        parentIndex(wikiId).forEach((id, parent) -> children.computeIfAbsent(parent, k -> new ArrayList<>()).add(id));

        List<Long> toDelete = new ArrayList<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(pageId));
        Set<Long> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (!seen.add(id)) {
                continue;
            }
            toDelete.add(id);
            queue.addAll(children.getOrDefault(id, List.of()));
        }
        pageMapper.deleteBatchIds(toDelete);
        touch(wikiId);
        return toDelete.size();
    }

    // ==================== 内部 ====================

    private WikiPage requirePage(Long wikiId, Long pageId) {
        WikiPage page = pageMapper.selectById(pageId);
        if (page == null || !Objects.equals(page.getWikiId(), wikiId)) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        return page;
    }

    private Map<Long, Long> parentIndex(Long wikiId) {
        Map<Long, Long> parents = new HashMap<>();
        pageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                        .select(WikiPage::getId, WikiPage::getParentId)
                        .eq(WikiPage::getWikiId, wikiId))
                .forEach(p -> parents.put(p.getId(), p.getParentId() == null ? 0L : p.getParentId()));
        return parents;
    }

    private int nextSortOrder(Long wikiId, long parentId) {
        return pageMapper.selectList(new LambdaQueryWrapper<WikiPage>()
                        .select(WikiPage::getId, WikiPage::getSortOrder)
                        .eq(WikiPage::getWikiId, wikiId)
                        .eq(WikiPage::getParentId, parentId))
                .stream()
                .map(WikiPage::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .map(v -> v + 1)
                .orElse(0);
    }

    private void resolveReference(WikiPage page, Long userId) {
        if (page.getRefId() == null) {
            return;
        }
        try {
            if ("note".equals(page.getPageType())) {
                Note note = noteService.getOwned(page.getRefId(), userId);
                page.setContent(note.getContent());
            } else if ("output".equals(page.getPageType())) {
                GeneratedOutput output = outputService.getOwned(page.getRefId(), userId);
                page.setContent(output.getContent());
            }
        } catch (BusinessException e) {
            page.setContent("> 引用的内容已被删除或不可访问。");
        }
    }

    private void applyPageEditable(WikiPage target, WikiPage src, Long userId) {
        String title = StringUtils.trimToNull(src.getTitle());
        String type = src.getPageType() != null && PAGE_TYPES.contains(src.getPageType()) ? src.getPageType() : "doc";
        Long refId = null;
        if ("note".equals(type) || "output".equals(type)) {
            if (src.getRefId() == null) {
                throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "引用页面需要指定 refId");
            }
            refId = src.getRefId();
            String refTitle = "note".equals(type)
                    ? noteService.getOwned(refId, userId).getTitle()
                    : outputService.getOwned(refId, userId).getTitle();
            title = title == null ? refTitle : title;
        }
        if (title == null || title.length() > 200) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "页面标题不能为空且不超过 200 字");
        }
        if ("link".equals(type) && !StringUtils.startsWithAny(StringUtils.trimToEmpty(src.getContent()), "http://", "https://")) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "链接页面的内容必须是 http(s) 地址");
        }
        target.setTitle(title);
        target.setPageType(type);
        target.setRefId(refId);
        target.setContent(refId == null ? src.getContent() : null);
    }

    private static void applyEditable(Wiki target, Wiki src) {
        String name = StringUtils.trimToNull(src.getName());
        if (name == null || name.length() > 100) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "Wiki 名称不能为空且不超过 100 字");
        }
        target.setName(name);
        target.setDescription(StringUtils.abbreviate(StringUtils.trimToNull(src.getDescription()), 500));
        String cover = StringUtils.trimToNull(src.getCoverUrl());
        target.setCoverUrl(cover != null && StringUtils.startsWithAny(cover, "http://", "https://", "/") ? cover : null);
        target.setTags(StudioTags.normalize(src.getTags()));
        if ("ACTIVE".equals(src.getStatus()) || "ARCHIVED".equals(src.getStatus())) {
            target.setStatus(src.getStatus());
        }
    }

    private void touch(Long wikiId) {
        Wiki wiki = new Wiki();
        wiki.setId(wikiId);
        wiki.setUpdateTime(LocalDateTime.now());
        wikiMapper.updateById(wiki);
    }
}

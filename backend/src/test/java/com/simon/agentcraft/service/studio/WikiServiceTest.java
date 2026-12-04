package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.studio.Wiki;
import com.simon.agentcraft.entity.studio.WikiPage;
import com.simon.agentcraft.entity.vo.studio.WikiPageNode;
import com.simon.agentcraft.mapper.WikiMapper;
import com.simon.agentcraft.mapper.WikiPageMapper;
import com.simon.agentcraft.support.MybatisPlusTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WikiServiceTest {

    private static final long OWNER = 7L;

    private WikiMapper wikiMapper;
    private WikiPageMapper pageMapper;
    private NoteService noteService;
    private GeneratedOutputService outputService;
    private WikiService service;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(Wiki.class, WikiPage.class);
    }

    @BeforeEach
    void setUp() {
        wikiMapper = mock(WikiMapper.class);
        pageMapper = mock(WikiPageMapper.class);
        noteService = mock(NoteService.class);
        outputService = mock(GeneratedOutputService.class);
        service = new WikiService(wikiMapper, pageMapper, noteService, outputService);

        Wiki wiki = new Wiki();
        wiki.setId(1L);
        wiki.setUserId(OWNER);
        wiki.setName("RAG 学习");
        when(wikiMapper.selectById(1L)).thenReturn(wiki);
    }

    private static WikiPage page(long id, long parent, int sort) {
        WikiPage p = new WikiPage();
        p.setId(id);
        p.setWikiId(1L);
        p.setParentId(parent);
        p.setSortOrder(sort);
        p.setTitle("P" + id);
        p.setPageType("doc");
        return p;
    }

    @Test
    void buildTreeNestsAndSortsAndKeepsOrphans() {
        List<WikiPageNode> roots = WikiService.buildTree(List.of(
                page(1, 0, 1), page(2, 0, 0), page(3, 1, 1), page(4, 1, 0), page(5, 99, 0)));

        assertThat(roots).extracting(WikiPageNode::getId).containsExactly(2L, 5L, 1L);
        WikiPageNode first = roots.get(2);
        assertThat(first.getChildren()).extracting(WikiPageNode::getId).containsExactly(4L, 3L);
    }

    @Test
    void otherUsersWikiIsHidden() {
        assertThatThrownBy(() -> service.tree(1L, 8L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(1L, 8L)).isInstanceOf(BusinessException.class);
        verify(wikiMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void pageFromAnotherWikiIsRejected() {
        WikiPage foreign = page(9, 0, 0);
        foreign.setWikiId(2L);
        when(pageMapper.selectById(9L)).thenReturn(foreign);

        assertThatThrownBy(() -> service.getPage(1L, 9L, OWNER)).isInstanceOf(BusinessException.class);
    }

    @Test
    void movingUnderOwnDescendantIsRejected() {
        when(pageMapper.selectById(1L)).thenReturn(page(1, 0, 0));
        when(pageMapper.selectById(3L)).thenReturn(page(3, 2, 0));
        when(pageMapper.selectList(any())).thenReturn(List.of(page(1, 0, 0), page(2, 1, 0), page(3, 2, 0)));

        assertThatThrownBy(() -> service.movePage(1L, 1L, 3L, 0, OWNER)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.movePage(1L, 1L, 1L, 0, OWNER)).isInstanceOf(BusinessException.class);
        verify(pageMapper, never()).updateById(any(WikiPage.class));
    }

    @Test
    void moveToPositionRenumbersSiblings() {
        WikiPage moving = page(5, 9, 0);
        when(pageMapper.selectById(5L)).thenReturn(moving);
        when(pageMapper.selectList(any())).thenReturn(List.of(page(1, 0, 0), page(2, 0, 1), page(3, 0, 2)));

        service.movePage(1L, 5L, 0L, 1, OWNER);

        ArgumentCaptor<WikiPage> captor = ArgumentCaptor.forClass(WikiPage.class);
        verify(pageMapper, times(3)).updateById(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(WikiPage::getId, WikiPage::getSortOrder)
                .containsExactly(tuple(5L, 1), tuple(2L, 2), tuple(3L, 3));
        assertThat(moving.getParentId()).isEqualTo(0L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void deletePageRemovesWholeSubtree() {
        when(pageMapper.selectById(1L)).thenReturn(page(1, 0, 0));
        when(pageMapper.selectList(any())).thenReturn(List.of(
                page(1, 0, 0), page(2, 1, 0), page(3, 2, 0), page(4, 0, 1)));

        int deleted = service.deletePage(1L, 1L, OWNER);

        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(pageMapper).deleteBatchIds(ids.capture());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(deleted).isEqualTo(3);
    }

    @Test
    void notePageTakesTitleFromNoteAndStoresNoContent() {
        Note note = new Note();
        note.setId(5L);
        note.setTitle("向量检索");
        when(noteService.getOwned(5L, OWNER)).thenReturn(note);
        when(pageMapper.selectList(any())).thenReturn(List.of());
        WikiPage input = new WikiPage();
        input.setPageType("note");
        input.setRefId(5L);
        input.setContent("会被忽略");

        WikiPage created = service.createPage(1L, input, OWNER);

        assertThat(created.getTitle()).isEqualTo("向量检索");
        assertThat(created.getContent()).isNull();
        assertThat(created.getParentId()).isZero();
        assertThat(created.getUserId()).isEqualTo(OWNER);
    }

    @Test
    void linkPageRequiresHttpUrl() {
        WikiPage input = new WikiPage();
        input.setTitle("危险链接");
        input.setPageType("link");
        input.setContent("javascript:alert(1)");

        assertThatThrownBy(() -> service.createPage(1L, input, OWNER)).isInstanceOf(BusinessException.class);
    }

    @Test
    void readingNotePageShowsPlaceholderWhenNoteIsGone() {
        WikiPage p = page(6, 0, 0);
        p.setPageType("note");
        p.setRefId(5L);
        when(pageMapper.selectById(6L)).thenReturn(p);
        when(noteService.getOwned(5L, OWNER)).thenThrow(new BusinessException("not found"));

        WikiPage read = service.getPage(1L, 6L, OWNER);

        assertThat(read.getContent()).contains("已被删除");
    }
}

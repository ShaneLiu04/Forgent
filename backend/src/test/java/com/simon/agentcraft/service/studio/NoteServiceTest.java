package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.vo.studio.NoteDetailVO;
import com.simon.agentcraft.mapper.NoteMapper;
import com.simon.agentcraft.support.MybatisPlusTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NoteServiceTest {

    private NoteMapper noteMapper;
    private StudioAiSupport ai;
    private NoteService service;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(Note.class);
    }

    @BeforeEach
    void setUp() {
        noteMapper = mock(NoteMapper.class);
        ai = mock(StudioAiSupport.class);
        service = new NoteService(noteMapper, ai);
    }

    private Note note(long id, long owner, String title, String content) {
        Note n = new Note();
        n.setId(id);
        n.setUserId(owner);
        n.setTitle(title);
        n.setContent(content);
        n.setStatus("ACTIVE");
        return n;
    }

    @Test
    void extractLinksSupportsAliasesAndDeduplicates() {
        String md = "见 [[RAG 基础]] 和 [[向量检索|Milvus]]，再看 [[RAG 基础]]。[[ ]] 不算";
        assertThat(NoteService.extractLinks(md)).containsExactly("RAG 基础", "向量检索");
        assertThat(NoteService.extractLinks(null)).isEmpty();
    }

    @Test
    void excerptStripsMarkdown() {
        String md = "# 标题\n\n- **重点** 见 [[RAG|检索]] 与 [文档](http://x)\n```java\ncode\n```";
        assertThat(NoteService.excerpt(md)).isEqualTo("标题 重点 见 RAG 与 文档");
    }

    @Test
    void createNormalizesTagsAndBuildsSummary() {
        Note input = note(0, 999, " 学习计划 ", "# 本周\n读完 RAG 论文");
        input.setTags("[\"rag\",\" rag \",\"\",\"论文\"]");

        Note created = service.create(input, 7L);

        assertThat(created.getUserId()).isEqualTo(7L);
        assertThat(created.getTitle()).isEqualTo("学习计划");
        assertThat(StudioTags.parse(created.getTags())).containsExactly("rag", "论文");
        assertThat(created.getSummary()).isEqualTo("本周 读完 RAG 论文");
        assertThat(created.getNoteKey()).startsWith("note-");
    }

    @Test
    void titleCannotContainLinkBrackets() {
        assertThatThrownBy(() -> service.create(note(0, 7, "a [[b]]", ""), 7L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void otherUsersNoteIsHidden() {
        when(noteMapper.selectById(1L)).thenReturn(note(1, 8, "私有", ""));
        assertThatThrownBy(() -> service.detail(1L, 7L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(1L, 7L)).isInstanceOf(BusinessException.class);
        verify(noteMapper, never()).deleteById(anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void detailResolvesOutgoingLinksAndVerifiesBacklinks() {
        Note current = note(1, 7, "RAG 基础", "参考 [[向量检索]] 与 [[不存在的笔记]]");
        when(noteMapper.selectById(1L)).thenReturn(current);
        Note target = note(2, 7, "向量检索", "");
        Note linking = note(3, 7, "学习路线", "先学 [[RAG 基础|RAG]]");
        Note falsePositive = note(4, 7, "代码", "`[[RAG 基础]]x` 被 LIKE 命中但其实是 [[RAG 基础2]]");
        falsePositive.setContent("只提到 [[RAG 基础2]]");
        when(noteMapper.selectList(any())).thenReturn(List.of(target), List.of(linking, falsePositive));

        NoteDetailVO vo = service.detail(1L, 7L);

        assertThat(vo.getOutgoing()).extracting(NoteDetailVO.LinkRef::getTitle).containsExactly("向量检索", "不存在的笔记");
        assertThat(vo.getOutgoing().get(0).getNoteId()).isEqualTo(2L);
        assertThat(vo.getOutgoing().get(1).getNoteId()).isNull();
        assertThat(vo.getBacklinks()).extracting(NoteDetailVO.LinkRef::getNoteId).containsExactly(3L);
    }

    @Test
    void tagsAreCountedAcrossNotes() {
        Note a = note(1, 7, "a", "");
        a.setTags("[\"rag\",\"论文\"]");
        Note b = note(2, 7, "b", "");
        b.setTags("[\"rag\"]");
        when(noteMapper.selectList(any())).thenReturn(List.of(a, b));

        List<Map<String, Object>> tags = service.tags(7L);

        assertThat(tags.get(0)).containsEntry("tag", "rag").containsEntry("count", 2);
        assertThat(tags).hasSize(2);
    }

    @Test
    void summarizeStoresModelOutput() {
        when(noteMapper.selectById(1L)).thenReturn(note(1, 7, "t", "很长的正文"));
        when(ai.complete(anyString(), anyString())).thenReturn("  一句话\n摘要 ");

        Note n = service.summarize(1L, 7L);

        assertThat(n.getSummary()).isEqualTo("一句话 摘要");
        verify(noteMapper).updateById(n);
    }
}

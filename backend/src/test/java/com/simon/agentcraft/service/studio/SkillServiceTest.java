package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.dto.studio.SkillRunRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.mapper.AgentSkillBindingMapper;
import com.simon.agentcraft.mapper.SkillMapper;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SkillServiceTest {

    private SkillMapper skillMapper;
    private AgentSkillBindingMapper bindingMapper;
    private StudioAiSupport ai;
    private SkillService service;

    @BeforeEach
    void setUp() {
        skillMapper = mock(SkillMapper.class);
        bindingMapper = mock(AgentSkillBindingMapper.class);
        ai = mock(StudioAiSupport.class);
        service = new SkillService(skillMapper, bindingMapper, ai);
    }

    private Skill skill(long id, int builtin, Long owner) {
        Skill s = new Skill();
        s.setId(id);
        s.setName("会议纪要");
        s.setBuiltin(builtin);
        s.setUserId(owner);
        s.setStatus("ACTIVE");
        s.setPromptTemplate("整理：{{input}}");
        return s;
    }

    @Test
    void renderTemplateReplacesPlaceholderOrAppendsInput() {
        assertThat(SkillService.renderTemplate("A {{input}} B {{input}}", " x ")).isEqualTo("A x B x");
        assertThat(SkillService.renderTemplate("总结下文", "正文")).isEqualTo("总结下文\n\n输入：\n正文");
        assertThat(SkillService.renderTemplate(null, "正文")).isEqualTo("正文");
    }

    @Test
    void builtinSkillIsVisibleToEveryoneButReadOnly() {
        when(skillMapper.selectById(1L)).thenReturn(skill(1L, 1, null));

        assertThat(service.getVisible(1L, 42L).getName()).isEqualTo("会议纪要");
        assertThatThrownBy(() -> service.update(1L, skill(1L, 0, 42L), 42L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(1L, 42L)).isInstanceOf(BusinessException.class);
        verify(skillMapper, never()).deleteById(anyLong());
    }

    @Test
    void privateSkillIsHiddenFromOthers() {
        when(skillMapper.selectById(2L)).thenReturn(skill(2L, 0, 7L));
        assertThatThrownBy(() -> service.getVisible(2L, 8L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void createForcesNonBuiltinAndOwner() {
        Skill input = skill(0L, 1, 999L);
        input.setCategory("unknown");

        Skill created = service.create(input, 7L);

        assertThat(created.getBuiltin()).isZero();
        assertThat(created.getUserId()).isEqualTo(7L);
        assertThat(created.getCategory()).isEqualTo("custom");
        assertThat(created.getSkillKey()).startsWith("skill-");
    }

    @Test
    void createRequiresPromptTemplate() {
        Skill input = skill(0L, 0, 7L);
        input.setPromptTemplate(" ");
        assertThatThrownBy(() -> service.create(input, 7L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void forkCopiesBuiltinIntoUserSkill() {
        when(skillMapper.selectById(1L)).thenReturn(skill(1L, 1, null));

        Skill fork = service.fork(1L, 7L);

        assertThat(fork.getName()).isEqualTo("会议纪要（副本）");
        assertThat(fork.getBuiltin()).isZero();
        assertThat(fork.getUserId()).isEqualTo(7L);
        assertThat(fork.getPromptTemplate()).isEqualTo("整理：{{input}}");
    }

    @Test
    void deleteRemovesBindings() {
        when(skillMapper.selectById(2L)).thenReturn(skill(2L, 0, 7L));
        service.delete(2L, 7L);
        verify(skillMapper).deleteById(2L);
        verify(bindingMapper).delete(any());
    }

    @Test
    void runUsesReferenceAndRequestKnowledgeBases() {
        Skill s = skill(1L, 1, null);
        s.setReferenceDocs("[3]");
        when(skillMapper.selectById(1L)).thenReturn(s);
        RetrievedChunk chunk = new RetrievedChunk();
        chunk.setContent("会议于周一召开");
        chunk.setSourceName("纪要模板.docx");
        when(ai.retrieve(anyString(), anyList(), anyInt())).thenReturn(List.of(chunk));
        when(ai.complete(anyString(), anyString())).thenReturn("## 纪要");

        SkillRunRequest req = new SkillRunRequest();
        req.setInput("周一例会记录");
        req.setKbIds(List.of(4L, 3L));
        StudioRunResult result = service.run(1L, req, 7L);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(ai).retrieve(eq("周一例会记录"), eq(List.of(3L, 4L)), anyInt());
        verify(ai).complete(anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("整理：周一例会记录", "纪要模板.docx");
        assertThat(result.getOutput()).isEqualTo("## 纪要");
        assertThat(result.getSources()).hasSize(1);
    }

    @Test
    void runWithoutKnowledgeBasesSkipsRetrieval() {
        when(skillMapper.selectById(1L)).thenReturn(skill(1L, 1, null));
        when(ai.complete(anyString(), anyString())).thenReturn("ok");
        SkillRunRequest req = new SkillRunRequest();
        req.setInput("内容");

        service.run(1L, req, 7L);

        verify(ai, never()).retrieve(anyString(), anyList(), anyInt());
    }
}

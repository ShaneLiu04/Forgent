package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.dto.studio.AgentChatRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.AgentSkillBinding;
import com.simon.agentcraft.entity.studio.CustomAgent;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.mapper.AgentSkillBindingMapper;
import com.simon.agentcraft.mapper.CustomAgentMapper;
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

class CustomAgentServiceTest {

    private static final long OWNER = 7L;

    private CustomAgentMapper customAgentMapper;
    private SkillMapper skillMapper;
    private AgentSkillBindingMapper bindingMapper;
    private SkillService skillService;
    private StudioAiSupport ai;
    private CustomAgentService service;

    @BeforeEach
    void setUp() {
        customAgentMapper = mock(CustomAgentMapper.class);
        skillMapper = mock(SkillMapper.class);
        bindingMapper = mock(AgentSkillBindingMapper.class);
        skillService = mock(SkillService.class);
        ai = mock(StudioAiSupport.class);
        service = new CustomAgentService(customAgentMapper, skillMapper, bindingMapper, skillService, ai);
    }

    private CustomAgent agent(long id, long owner) {
        CustomAgent a = new CustomAgent();
        a.setId(id);
        a.setName("论文助手");
        a.setUserId(owner);
        a.setStatus("ACTIVE");
        a.setOutputStyle("structured");
        return a;
    }

    @Test
    void shouldCreateAgentWithGeneratedKeyAndOwner() {
        CustomAgent input = new CustomAgent();
        input.setName("测试Agent");
        input.setUserId(999L);
        input.setKbIds("1, 2,2");
        when(customAgentMapper.insert(any(CustomAgent.class))).thenAnswer(inv -> {
            CustomAgent a = inv.getArgument(0);
            a.setId(1L);
            return 1;
        });

        CustomAgent created = service.create(input, OWNER);

        assertThat(created.getId()).isEqualTo(1L);
        assertThat(created.getAgentKey()).startsWith("agent-");
        assertThat(created.getStatus()).isEqualTo("ACTIVE");
        assertThat(created.getUserId()).isEqualTo(OWNER);
        assertThat(created.getKbIds()).isEqualTo("[1,2]");
        assertThat(created.getOutputStyle()).isEqualTo("concise");
    }

    @Test
    void shouldRejectBlankName() {
        assertThatThrownBy(() -> service.create(new CustomAgent(), OWNER)).isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldHideOtherUsersAgent() {
        when(customAgentMapper.selectById(1L)).thenReturn(agent(1L, 8L));

        assertThatThrownBy(() -> service.getOwned(1L, OWNER)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(1L, OWNER)).isInstanceOf(BusinessException.class);
        verify(customAgentMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateShouldNotTransferOwnership() {
        when(customAgentMapper.selectById(1L)).thenReturn(agent(1L, OWNER));
        CustomAgent input = agent(1L, 999L);
        input.setName("新名字");

        CustomAgent updated = service.update(1L, input, OWNER);

        assertThat(updated.getUserId()).isEqualTo(OWNER);
        assertThat(updated.getName()).isEqualTo("新名字");
    }

    @Test
    void shouldDeleteAgentAndBindings() {
        when(customAgentMapper.selectById(1L)).thenReturn(agent(1L, OWNER));
        service.delete(1L, OWNER);
        verify(customAgentMapper, times(1)).deleteById(1L);
        verify(bindingMapper, times(1)).delete(any());
    }

    @Test
    void shouldBindOnlyVisibleSkills() {
        when(customAgentMapper.selectById(1L)).thenReturn(agent(1L, OWNER));
        service.bindSkills(1L, List.of(2L, 3L, 3L), OWNER);
        verify(skillService).getVisible(2L, OWNER);
        verify(skillService).getVisible(3L, OWNER);
        verify(bindingMapper, times(2)).insert(any(AgentSkillBinding.class));
    }

    @Test
    void bindingInvisibleSkillShouldFailBeforeChangingBindings() {
        when(customAgentMapper.selectById(1L)).thenReturn(agent(1L, OWNER));
        when(skillService.getVisible(9L, OWNER)).thenThrow(new BusinessException("not found"));

        assertThatThrownBy(() -> service.bindSkills(1L, List.of(9L), OWNER)).isInstanceOf(BusinessException.class);
        verify(bindingMapper, never()).delete(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void chatShouldCombineSkillsKnowledgeAndHistory() {
        CustomAgent a = agent(1L, OWNER);
        a.setKbIds("[5]");
        a.setSystemPrompt("你是论文助手。");
        when(customAgentMapper.selectById(1L)).thenReturn(a);
        AgentSkillBinding binding = new AgentSkillBinding();
        binding.setSkillId(3L);
        when(bindingMapper.selectList(any())).thenReturn(List.of(binding));
        Skill skill = new Skill();
        skill.setName("论文精读");
        skill.setStatus("ACTIVE");
        skill.setPromptTemplate("精读：{{input}}");
        when(skillMapper.selectBatchIds(any())).thenReturn(List.of(skill));
        RetrievedChunk chunk = new RetrievedChunk();
        chunk.setContent("Transformer 使用自注意力。");
        chunk.setSourceName("attention.pdf");
        chunk.setKnowledgeBaseId(5L);
        when(ai.retrieve(eq("讲讲注意力"), eq(List.of(5L)), anyInt())).thenReturn(List.of(chunk));
        when(ai.complete(anyString(), anyList(), anyString(), any())).thenReturn("自注意力让每个词关注其他词 [1]");

        AgentChatRequest req = new AgentChatRequest();
        req.setMessage("讲讲注意力");
        AgentChatRequest.HistoryTurn turn = new AgentChatRequest.HistoryTurn();
        turn.setRole("user");
        turn.setContent("你好");
        req.setHistory(List.of(turn));

        StudioRunResult result = service.chat(1L, req, OWNER);

        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<StudioAiSupport.Turn>> history = ArgumentCaptor.forClass(List.class);
        verify(ai).complete(system.capture(), history.capture(), eq("讲讲注意力"), any());
        assertThat(system.getValue()).contains("你是论文助手。", "论文精读", "使用标题", "attention.pdf");
        assertThat(history.getValue()).hasSize(1);
        assertThat(result.getSkills()).containsExactly("论文精读");
        assertThat(result.getSources()).hasSize(1);
        assertThat(result.getSources().get(0).getKbId()).isEqualTo(5L);
    }

    @Test
    void disabledAgentCannotChat() {
        CustomAgent a = agent(1L, OWNER);
        a.setStatus("DISABLED");
        when(customAgentMapper.selectById(1L)).thenReturn(a);
        AgentChatRequest req = new AgentChatRequest();
        req.setMessage("hi");

        assertThatThrownBy(() -> service.chat(1L, req, OWNER)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(ai);
    }
}

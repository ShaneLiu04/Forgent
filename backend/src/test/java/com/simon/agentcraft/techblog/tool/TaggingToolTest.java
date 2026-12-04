package com.simon.agentcraft.techblog.tool;

import com.simon.agentcraft.config.AiConfigHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 标签工具单元测试
 */
@ExtendWith(MockitoExtension.class)
class TaggingToolTest {

    @Mock
    private AiConfigHolder aiConfigHolder;

    @Mock
    private ChatModel chatModel;

    @Test
    void shouldReturnValidTags() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("[\"Agent\", \"RAG\"]"), null))));

        TaggingTool tool = new TaggingTool(aiConfigHolder);
        List<String> tags = tool.tag("Agent Systems", "Summary", "Excerpt");
        assertThat(tags).containsExactly("Agent", "RAG");
    }

    @Test
    void shouldFilterInvalidTags() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("[\"Agent\", \"Invalid\"]"), null))));

        TaggingTool tool = new TaggingTool(aiConfigHolder);
        List<String> tags = tool.tag("Title", "Summary", "Excerpt");
        assertThat(tags).containsExactly("Agent");
    }
}

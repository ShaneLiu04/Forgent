package com.simon.agentcraft.techblog.tool;

import com.simon.agentcraft.config.AiConfigHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 翻译工具单元测试
 */
@ExtendWith(MockitoExtension.class)
class TranslationToolTest {

    @Mock
    private AiConfigHolder aiConfigHolder;

    @Mock
    private ChatModel chatModel;

    @Test
    void shouldTranslatePlainText() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(
                        new org.springframework.ai.chat.messages.AssistantMessage("这是中文翻译"), null))));

        TranslationTool tool = new TranslationTool(aiConfigHolder);
        String result = tool.translate("This is English content.");
        assertThat(result).contains("这是中文翻译");
    }

    @Test
    void shouldProtectCodeBlock() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(
                        new org.springframework.ai.chat.messages.AssistantMessage("代码外部中文"), null))));

        TranslationTool tool = new TranslationTool(aiConfigHolder);
        String content = "Intro text.\n```java\nint x = 1;\n```\nOutro text.";
        String result = tool.translate(content);
        assertThat(result).contains("```java").contains("int x = 1");
    }

    @Test
    void shouldReturnEmptyForBlankInput() {
        TranslationTool tool = new TranslationTool(aiConfigHolder);
        assertThat(tool.translate("")).isEmpty();
        assertThat(tool.translate("   ")).isEmpty();
    }
}

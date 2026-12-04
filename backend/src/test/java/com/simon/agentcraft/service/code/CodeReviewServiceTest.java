package com.simon.agentcraft.service.code;

import com.simon.agentcraft.config.AiConfigHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CodeReviewServiceTest {

    private AiConfigHolder aiConfigHolder;
    private ChatModel chatModel;
    private CodeReviewService service;

    @BeforeEach
    void setUp() {
        aiConfigHolder = mock(AiConfigHolder.class);
        chatModel = mock(ChatModel.class);
        service = new CodeReviewService(aiConfigHolder);
    }

    @Test
    void shouldReturnIssuesFromModelResponse() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(anyString()))
                .thenReturn("1. 缺少空指针检查\n2. 变量命名不够清晰");

        List<String> issues = service.review("String s = null; s.length();", "java");

        assertThat(issues).hasSize(2);
        assertThat(issues.get(0)).contains("空指针");
    }

    @Test
    void shouldReturnFallbackWhenModelUnavailable() {
        when(aiConfigHolder.getChatModel()).thenReturn(null);

        List<String> issues = service.review("code", "java");

        assertThat(issues).containsExactly("代码审查服务暂时不可用，请检查 AI 模型配置");
    }

    @Test
    void shouldExplainCodeFromModelResponse() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(anyString())).thenReturn("该函数用于计算两数之和。");

        String explanation = service.explain("int add(int a,int b){return a+b;}", "java");

        assertThat(explanation).contains("两数之和");
    }

    @Test
    void shouldHandleEmptyCode() {
        List<String> issues = service.review("", "java");
        assertThat(issues).containsExactly("代码内容为空，无需审查");

        String explanation = service.explain("   ", "java");
        assertThat(explanation).isEqualTo("代码内容为空，无法解释");
    }
}

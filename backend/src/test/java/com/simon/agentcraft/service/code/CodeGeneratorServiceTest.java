package com.simon.agentcraft.service.code;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.model.CodeArtifact;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CodeGeneratorServiceTest {

    private AiConfigHolder aiConfigHolder;
    private ChatModel chatModel;
    private CodeGeneratorService service;

    @BeforeEach
    void setUp() {
        aiConfigHolder = mock(AiConfigHolder.class);
        chatModel = mock(ChatModel.class);
        service = new CodeGeneratorService(aiConfigHolder);
    }

    @Test
    void shouldGenerateCodeFromModelResponse() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(anyString()))
                .thenReturn("```java\npublic class Hello {\n}\n```\n\n简单的 Hello 类");

        CodeArtifact artifact = service.generate("生成一个 Hello 类", "java", "无");

        assertThat(artifact.getCode()).contains("public class Hello");
        assertThat(artifact.getLanguage()).isEqualTo("java");
        assertThat(artifact.getExplanation()).contains("Hello");
        assertThat(artifact.getFileName()).endsWith(".java");
        assertThat(artifact.getLineCount()).isPositive();
        assertThat(artifact.getComplexityScore()).isBetween(1, 10);
    }

    @Test
    void shouldReturnFallbackWhenModelUnavailable() {
        when(aiConfigHolder.getChatModel()).thenReturn(null);

        CodeArtifact artifact = service.generate("生成代码", "python", "");

        assertThat(artifact.getCode()).contains("暂时不可用");
        assertThat(artifact.getExplanation()).contains("AI 模型调用失败");
        assertThat(artifact.getDependencies()).isEmpty();
    }

    @Test
    void shouldExtractDependenciesFromResponse() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(anyString()))
                .thenReturn("Dependencies: lombok, spring-boot-starter-web\n```java\nclass A {}\n```");

        CodeArtifact artifact = service.generate("生成代码", "java", "");

        assertThat(artifact.getDependencies()).containsExactly("lombok", "spring-boot-starter-web");
    }

    @Test
    void shouldGenerateTestsFromModelResponse() {
        when(aiConfigHolder.getChatModel()).thenReturn(chatModel);
        when(chatModel.call(anyString()))
                .thenReturn("```java\n@Test\nvoid test() {}\n\n@Test\nvoid test2() {}\n```");

        List<String> tests = service.generateTests("code", "java", "JUnit5");

        assertThat(tests).isNotEmpty();
    }
}

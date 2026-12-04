package com.simon.agentcraft.multimodal;

import com.simon.agentcraft.multimodal.config.MultimodalConfig;
import com.simon.agentcraft.multimodal.controller.MultimodalChatController;
import com.simon.agentcraft.multimodal.dto.MultimodalChatResponse;
import com.simon.agentcraft.multimodal.embedding.MultimodalEmbeddingService;
import com.simon.agentcraft.multimodal.embedding.MultimodalEmbeddingService.MultimodalEmbeddingException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MultimodalCorrectnessTest {

    @SuppressWarnings("unchecked")
    private static MultimodalEmbeddingService service(EmbeddingModel model, int dimension) {
        MultimodalConfig config = new MultimodalConfig();
        config.setEmbeddingDimension(dimension);
        ObjectProvider<EmbeddingModel> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(model);
        return new MultimodalEmbeddingService(config, provider);
    }

    @Test
    void embedTextUsesRealEmbeddingModel() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        when(model.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        assertThat(service(model, 3).embedText("发票截图")).containsExactly(0.1f, 0.2f, 0.3f);
    }

    @Test
    void dimensionMismatchFailsInsteadOfFakingVector() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        when(model.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f});

        assertThatThrownBy(() -> service(model, 1024).embedText("x"))
                .isInstanceOf(MultimodalEmbeddingException.class)
                .hasMessageContaining("维度");
    }

    @Test
    void missingEmbeddingModelFailsClosed() {
        assertThatThrownBy(() -> service(null, 3).embedText("x"))
                .isInstanceOf(MultimodalEmbeddingException.class);
    }

    @Test
    void emptyImageIsRejected() {
        EmbeddingModel model = mock(EmbeddingModel.class);
        assertThatThrownBy(() -> service(model, 3).embedImage(""))
                .isInstanceOf(MultimodalEmbeddingException.class);
    }

    @Test
    void promptNumbersSourcesAndForbidsFabrication() throws Exception {
        MultimodalChatResponse.RetrievalSource s = new MultimodalChatResponse.RetrievalSource();
        s.setSourceName("运维手册");
        s.setPageNumber(3);
        s.setContent("重启服务前先摘除流量。");

        Method build = MultimodalChatController.class.getDeclaredMethod("buildPrompt", String.class, List.class);
        build.setAccessible(true);
        Prompt prompt = (Prompt) build.invoke(null, "怎么重启？", List.of(s));
        String rendered = prompt.getContents();

        assertThat(rendered).contains("[1] 《运维手册》 第 3 页", "重启服务前先摘除流量", "不要编造", "怎么重启？");
    }
}

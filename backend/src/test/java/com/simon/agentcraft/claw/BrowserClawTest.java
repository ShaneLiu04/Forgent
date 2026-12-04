package com.simon.agentcraft.claw;

import com.simon.agentcraft.mcp.WebBridgeService;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * BrowserClaw 单元测试：验证 action 路由、参数模式与错误结构化返回。
 */
@ExtendWith(MockitoExtension.class)
public class BrowserClawTest {

    @Mock
    private WebBridgeService webBridgeService;

    private BrowserClaw browserClaw;

    @BeforeEach
    void setUp() {
        browserClaw = new BrowserClaw(webBridgeService);
    }

    @Test
    void shouldReturnCorrectMetadata() {
        assertThat(browserClaw.getClawId()).isEqualTo("browser");
        assertThat(browserClaw.getClawName()).isEqualTo("浏览器工具");
        assertThat(browserClaw.getCapability()).isEqualTo("browser_automation");
        assertThat(browserClaw.getClawType()).isEqualTo(Claw.ClawType.EXTERNAL);
    }

    @Test
    void shouldProvideJsonSchema() {
        Map<String, Object> schema = browserClaw.getParameterSchema();
        assertThat(schema).containsKey("properties");
        assertThat(schema).containsKey("required");
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        assertThat(properties).containsKeys("action", "url", "query", "selector", "value", "maxResults", "scrollDirection", "scrollAmount", "base64");
    }

    @Test
    void shouldExecuteNavigate() {
        when(webBridgeService.getPageTitle()).thenReturn("Test Title");
        when(webBridgeService.getPageText()).thenReturn("Test Content");

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.NAVIGATE);
        input.setUrl("https://docs.spring.io");

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getAction()).isEqualTo("NAVIGATE");
        assertThat(result.getTitle()).isEqualTo("Test Title");
        assertThat(result.getContent()).isEqualTo("Test Content");
        verify(webBridgeService).navigate("https://docs.spring.io");
    }

    @Test
    void shouldExecuteExtract() {
        when(webBridgeService.extractContent("h1")).thenReturn("Heading");

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.EXTRACT);
        input.setUrl("https://github.com");
        input.setSelector("h1");

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getContent()).isEqualTo("Heading");
        verify(webBridgeService).navigate("https://github.com");
        verify(webBridgeService).extractContent("h1");
    }

    @Test
    void shouldExecuteSearch() {
        RetrievedChunk chunk = new RetrievedChunk();
        chunk.setContent("result");
        when(webBridgeService.webSearch("query", 5)).thenReturn(List.of(chunk));

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.SEARCH);
        input.setQuery("query");

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getSearchResults()).hasSize(1);
        verify(webBridgeService).webSearch("query", 5);
    }

    @Test
    void shouldExecuteScreenshotBase64() {
        when(webBridgeService.takeScreenshot(true)).thenReturn("base64data");

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.SCREENSHOT);
        input.setUrl("https://openai.com");
        input.setBase64(true);

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getScreenshotBase64()).isEqualTo("base64data");
        assertThat(result.getScreenshotPath()).isNull();
        verify(webBridgeService).navigate("https://openai.com");
        verify(webBridgeService).takeScreenshot(true);
    }

    @Test
    void shouldExecuteScreenshotPath() {
        when(webBridgeService.takeScreenshot(false)).thenReturn("/tmp/file.png");

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.SCREENSHOT);
        input.setUrl("https://openai.com");
        input.setBase64(false);

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getScreenshotPath()).isEqualTo("/tmp/file.png");
        assertThat(result.getScreenshotBase64()).isNull();
    }

    @Test
    void shouldReturnStructuredError() {
        doThrow(new RuntimeException("element not found")).when(webBridgeService).click("#btn");

        BrowserClaw.BrowserInput input = new BrowserClaw.BrowserInput();
        input.setAction(BrowserClaw.BrowserInput.Action.CLICK);
        input.setSelector("#btn");

        BrowserClaw.BrowserResult result = browserClaw.execute(input);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getError()).contains("RuntimeException").contains("element not found");
    }

    @Test
    void shouldRejectNullAction() {
        BrowserClaw.BrowserResult result = browserClaw.execute(null);
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getError()).contains("action");
    }

    @Test
    void mcpToolShouldDelegateToExecute() {
        when(webBridgeService.getPageTitle()).thenReturn("Title");
        when(webBridgeService.getPageText()).thenReturn("Text");

        BrowserClaw.BrowserResult result = browserClaw.browser(
                "NAVIGATE", "https://anthropic.com", null, null, null, null, null, null, null);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getAction()).isEqualTo("NAVIGATE");
        verify(webBridgeService).navigate("https://anthropic.com");
    }

    @Test
    void mcpToolShouldReturnErrorForInvalidAction() {
        BrowserClaw.BrowserResult result = browserClaw.browser(
                "INVALID", null, null, null, null, null, null, null, null);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getError()).contains("不支持的 action");
    }
}

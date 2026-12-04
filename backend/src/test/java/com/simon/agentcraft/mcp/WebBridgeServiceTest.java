package com.simon.agentcraft.mcp;

import com.microsoft.playwright.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * WebBridgeService 单元测试
 * <p>
 * 使用 Mockito 模拟 Playwright Page，验证 URL 白名单、导航与页面内容提取逻辑。
 * 不启动真实浏览器，测试可在任意环境快速执行。
 * </p>
 */
class WebBridgeServiceTest {

    private final WebSearchTool webSearchTool = mock(WebSearchTool.class);

    @Test
    void shouldAllowWhitelistedUrl() {
        Page page = mock(Page.class);
        WebBridgeService service = new WebBridgeService(page, webSearchTool);

        // 白名单内域名不应抛异常
        assertDoesNotThrow(() -> service.navigate("https://docs.spring.io/spring-ai"));
    }

    @Test
    void shouldBlockNonWhitelistedUrl() {
        Page page = mock(Page.class);
        WebBridgeService service = new WebBridgeService(page, webSearchTool);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.navigate("https://example.com/malicious"));
        assertTrue(ex.getMessage().contains("白名单"));
    }

    @Test
    void shouldBlockNonHttpProtocol() {
        Page page = mock(Page.class);
        WebBridgeService service = new WebBridgeService(page, webSearchTool);

        assertThrows(BusinessException.class, () -> service.navigate("file:///etc/passwd"));
    }

    @Test
    void shouldExtractPageTitle() {
        Page page = mock(Page.class);
        when(page.title()).thenReturn("Spring AI Reference");
        WebBridgeService service = new WebBridgeService(page, webSearchTool);

        assertEquals("Spring AI Reference", service.getPageTitle());
    }

    @Test
    void shouldReturnEmptySearchWhenQueryBlank() {
        Page page = mock(Page.class);
        WebBridgeService service = new WebBridgeService(page, webSearchTool);

        assertTrue(service.webSearch("", 5).isEmpty());
        verifyNoInteractions(webSearchTool);
    }
}

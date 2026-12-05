package com.simon.agentcraft.mcp;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.WaitUntilState;
import com.microsoft.playwright.options.ScreenshotType;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * WebBridgeService：浏览器自动化服务，基于 Playwright 实现真实浏览器驱动。
 *
 * 设计要点：
 * 1. 所有浏览器操作串行化：Page 非线程安全，使用 ReentrantLock 保证同一时刻仅有一个操作在执行。
 * 2. Playwright/Browser 延迟初始化：首次使用时才启动 Chromium，避免 Spring 启动阶段强依赖浏览器二进制文件。
 * 3. URL 白名单：仅允许访问公开技术域名，防止 LLM 通过浏览器访问任意内网或恶意站点。
 * 4. 搜索能力委托 WebSearchTool：复用已有的 Tavily 配置与降级逻辑，避免重复实现。
 * 5. 截图支持 base64/临时文件两种返回模式，满足 MCP 工具不同消费场景。
 * 6. 生命周期管理：提供 @PreDestroy close() 方法，按 Page -> Browser -> Playwright 顺序释放资源。
 * 7. 未创建线程池：本服务为同步阻塞模型，无需额外线程池。
 */
@Slf4j
@Service
public class WebBridgeService {

    /** 允许访问的公开技术域名白名单 */
    private static final List<String> URL_WHITELIST = List.of(
            "anthropic.com",
            "openai.com",
            "deepmind.google",
            "ai.meta.com",
            "wikipedia.org",
            "github.com",
            "stackoverflow.com",
            "docs.spring.io"
    );

    private final ReentrantLock lock = new ReentrantLock();
    private final WebSearchTool webSearchTool;

    private Playwright playwright;
    private Browser browser;
    private Page page;

    /**
     * Spring 构造器：不立即启动浏览器，首次访问页面时延迟初始化。
     */
    @org.springframework.beans.factory.annotation.Autowired
    public WebBridgeService(WebSearchTool webSearchTool) {
        this.webSearchTool = webSearchTool;
    }

    /**
     * 测试构造器：直接注入 mock Page，避免启动真实 Playwright。
     */
    WebBridgeService(Page page, WebSearchTool webSearchTool) {
        this.webSearchTool = webSearchTool;
        this.page = page;
    }

    /**
     * 导航到指定 URL 并等待 DOMContentLoaded。
     */
    public void navigate(String url) {
        validateUrl(url);
        runWithPage(page -> page.navigate(url, new Page.NavigateOptions()
                .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)));
    }

    /**
     * 获取当前页面标题。
     */
    public String getPageTitle() {
        return callWithPage(Page::title);
    }

    /**
     * 提取页面可见文本（body.innerText）。
     */
    public String getPageText() {
        return callWithPage(page -> {
            Object result = page.evaluate("document.body ? document.body.innerText : ''");
            return result != null ? result.toString() : "";
        });
    }

    /**
     * 根据 CSS 选择器提取元素文本。
     */
    public String extractContent(String selector) {
        if (!StringUtils.hasText(selector)) {
            throw new BusinessException("CSS 选择器不能为空");
        }
        return callWithPage(page -> page.textContent(selector));
    }

    /**
     * 执行网页搜索（委托 WebSearchTool / Tavily）。
     * 若未配置 Tavily 或搜索被禁用，返回空列表。
     */
    public List<RetrievedChunk> webSearch(String query, int maxResults) {
        if (!StringUtils.hasText(query) || maxResults <= 0) {
            return List.of();
        }
        return webSearchTool.webSearch(query, maxResults);
    }

    /**
     * 执行网页搜索，默认最多返回 5 条。
     */
    public List<RetrievedChunk> webSearch(String query) {
        return webSearch(query, 5);
    }

    /**
     * 截取页面截图。
     *
     * @param base64 true 返回 base64 编码的 PNG 字符串；false 保存为临时文件并返回绝对路径。
     */
    public String takeScreenshot(boolean base64) {
        return callWithPage(page -> {
            byte[] bytes = page.screenshot(new Page.ScreenshotOptions()
                    .setType(ScreenshotType.PNG));
            if (base64) {
                return Base64.getEncoder().encodeToString(bytes);
            }
            try {
                Path tempFile = Files.createTempFile("webbridge-", ".png");
                Files.write(tempFile, bytes);
                return tempFile.toAbsolutePath().toString();
            } catch (IOException e) {
                throw new BusinessException("截图保存临时文件失败: " + e.getMessage());
            }
        });
    }

    /**
     * 点击指定元素。
     */
    public void click(String selector) {
        if (!StringUtils.hasText(selector)) {
            throw new BusinessException("CSS 选择器不能为空");
        }
        runWithPage(page -> page.click(selector));
    }

    /**
     * 在输入框填写内容。
     */
    public void fill(String selector, String value) {
        if (!StringUtils.hasText(selector)) {
            throw new BusinessException("CSS 选择器不能为空");
        }
        runWithPage(page -> page.fill(selector, value != null ? value : ""));
    }

    /**
     * 滚动页面。
     *
     * @param direction 滚动方向：up / down（其他值按 down 处理）。
     * @param amount    滚动距离（像素）。
     */
    public void scroll(String direction, int amount) {
        int delta = "up".equalsIgnoreCase(direction) ? -Math.abs(amount) : Math.abs(amount);
        runWithPage(page -> page.evaluate("window.scrollBy(0, " + delta + ")"));
    }

    /**
     * 关闭浏览器资源。
     */
    @PreDestroy
    public void close() {
        lock.lock();
        try {
            if (page != null) {
                try {
                    page.close();
                } catch (Exception e) {
                    log.warn("[WebBridgeService] 关闭 Page 失败", e);
                }
            }
            if (browser != null) {
                try {
                    browser.close();
                } catch (Exception e) {
                    log.warn("[WebBridgeService] 关闭 Browser 失败", e);
                }
            }
            if (playwright != null) {
                try {
                    playwright.close();
                } catch (Exception e) {
                    log.warn("[WebBridgeService] 关闭 Playwright 失败", e);
                }
            }
            log.info("[WebBridgeService] 浏览器资源已释放");
        } finally {
            lock.unlock();
        }
    }

    // ======================== 内部方法 ========================

    private void runWithPage(Consumer<Page> action) {
        lock.lock();
        try {
            action.accept(getPage());
        } finally {
            lock.unlock();
        }
    }

    private <T> T callWithPage(Function<Page, T> action) {
        lock.lock();
        try {
            return action.apply(getPage());
        } finally {
            lock.unlock();
        }
    }

    private Page getPage() {
        if (page != null) {
            return page;
        }
        ensureBrowser();
        page = browser.newPage();
        installNavigationGuard(page);
        return page;
    }

    /**
     * 对每一次导航（包括白名单站点返回的 30x 跳转）重新做 URL 校验，
     * 防止开放重定向把浏览器带到内网地址。
     */
    private void installNavigationGuard(Page target) {
        target.route("**/*", route -> {
            if (route.request().isNavigationRequest()) {
                try {
                    validateUrl(route.request().url());
                } catch (RuntimeException e) {
                    log.warn("[WebBridgeService] 阻断非白名单导航: {}", route.request().url());
                    route.abort("blockedbyclient");
                    return;
                }
            }
            route.resume();
        });
    }

    private synchronized void ensureBrowser() {
        if (browser != null) {
            return;
        }
        if (playwright != null) {
            try {
                playwright.close();
            } catch (Exception ignored) {
                // 忽略清理失败
            }
        }
        try {
            playwright = Playwright.create();
            browser = playwright.chromium().launch();
            log.info("[WebBridgeService] Playwright Chromium 已启动");
        } catch (Exception e) {
            log.error("[WebBridgeService] Playwright 初始化失败", e);
            throw new BusinessException("浏览器引擎初始化失败: " + e.getMessage());
        }
    }

    private void validateUrl(String url) {
        if (!StringUtils.hasText(url)) {
            throw new BusinessException("URL 不能为空");
        }
        URL parsedUrl;
        try {
            parsedUrl = new URL(url);
        } catch (MalformedURLException e) {
            try {
                parsedUrl = new URL("https://" + url);
            } catch (MalformedURLException ex) {
                throw new BusinessException("非法 URL: " + url);
            }
        }
        String protocol = parsedUrl.getProtocol();
        if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
            throw new BusinessException("仅支持 http/https 协议: " + url);
        }
        String host = parsedUrl.getHost();
        if (!StringUtils.hasText(host)) {
            throw new BusinessException("无法解析 URL 主机名: " + url);
        }
        String lowerHost = host.toLowerCase(java.util.Locale.ROOT);
        boolean allowed = URL_WHITELIST.stream()
                .anyMatch(domain -> lowerHost.equals(domain) || lowerHost.endsWith("." + domain));
        if (!allowed) {
            throw new BusinessException("URL 不在白名单内，禁止访问: " + url);
        }
        try {
            com.simon.agentcraft.security.SafeUrlValidator.validate(parsedUrl.toString());
        } catch (com.simon.agentcraft.security.SafeUrlValidator.UnsafeUrlException e) {
            throw new BusinessException("URL 指向内网或保留地址，禁止访问");
        }
    }
}

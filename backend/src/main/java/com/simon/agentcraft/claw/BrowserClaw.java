package com.simon.agentcraft.claw;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.mcp.WebBridgeService;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * BrowserClaw：浏览器工具爪，封装网页浏览和自动化操作能力。
 *
 * 设计要点：
 * 1. 同时实现 Claw 接口与 MCP @Tool 方法，兼顾内部编排与外部 function-calling。
 * 2. 通过 getParameterSchema 向内部 Agent 暴露完整 JSON Schema，帮助 LLM 理解各 action 参数。
 * 3. 截图结果区分 base64 字符串与临时文件路径，避免 LLM 误用。
 * 4. 错误时返回结构化 BrowserResult（success=false + error），不向上抛异常导致调用链中断。
 * 5. 所有 URL 访问均委托 WebBridgeService 进行白名单校验。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BrowserClaw implements Claw<BrowserClaw.BrowserInput, BrowserClaw.BrowserResult> {

    public static final String TOOL_NAME = "browser";

    private final WebBridgeService webBridgeService;

    @Override
    public String getClawId() {
        return TOOL_NAME;
    }

    @Override
    public String getClawName() {
        return "浏览器工具";
    }

    @Override
    public String getClawDescription() {
        return "网页浏览、内容提取、自动化操作和截图。基于 Playwright 驱动真实浏览器，仅允许访问白名单内的公开技术域名。";
    }

    @Override
    public ClawType getClawType() {
        return ClawType.EXTERNAL;
    }

    @Override
    public String getCapability() {
        return "browser_automation";
    }

    @Override
    public BrowserResult execute(BrowserInput input) {
        log.info("[BrowserClaw] 执行操作: action={} url={}",
                input != null ? input.getAction() : null,
                input != null ? input.getUrl() : null);

        BrowserResult result = new BrowserResult();
        if (input == null || input.getAction() == null) {
            result.setSuccess(false);
            result.setError("action 不能为空");
            return result;
        }

        result.setAction(input.getAction().name());
        result.setUrl(input.getUrl());

        try {
            switch (input.getAction()) {
                case NAVIGATE -> {
                    webBridgeService.navigate(input.getUrl());
                    result.setTitle(webBridgeService.getPageTitle());
                    result.setContent(webBridgeService.getPageText());
                }
                case EXTRACT -> {
                    webBridgeService.navigate(input.getUrl());
                    result.setContent(webBridgeService.extractContent(input.getSelector()));
                }
                case SEARCH -> {
                    List<RetrievedChunk> searchResults = webBridgeService.webSearch(input.getQuery(), input.getMaxResults());
                    result.setSearchResults(searchResults);
                }
                case SCREENSHOT -> {
                    webBridgeService.navigate(input.getUrl());
                    String screenshot = webBridgeService.takeScreenshot(input.isBase64());
                    if (input.isBase64()) {
                        result.setScreenshotBase64(screenshot);
                    } else {
                        result.setScreenshotPath(screenshot);
                    }
                }
                case CLICK -> {
                    webBridgeService.click(input.getSelector());
                    result.setContent("点击成功");
                }
                case FILL -> {
                    webBridgeService.fill(input.getSelector(), input.getValue());
                    result.setContent("填写成功");
                }
                case SCROLL -> {
                    webBridgeService.scroll(input.getScrollDirection(), input.getScrollAmount());
                    result.setContent("滚动成功");
                }
            }
            result.setSuccess(true);
        } catch (Exception e) {
            log.error("[BrowserClaw] 执行失败: action={}", input.getAction(), e);
            result.setSuccess(false);
            result.setError(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return result;
    }

    /**
     * MCP Tool：浏览器自动化统一入口。
     */
    @Tool(name = TOOL_NAME, description = "浏览器自动化：网页浏览、内容提取、联网搜索、截图、点击、填写、滚动。仅允许访问白名单内的公开技术域名")
    public BrowserResult browser(
            @ToolParam(description = "操作类型：NAVIGATE/EXTRACT/SEARCH/SCREENSHOT/CLICK/FILL/SCROLL") String action,
            @ToolParam(description = "目标URL，NAVIGATE/EXTRACT/SCREENSHOT 时必填", required = false) String url,
            @ToolParam(description = "搜索关键词，SEARCH 时必填", required = false) String query,
            @ToolParam(description = "CSS选择器，EXTRACT/CLICK/FILL 时必填", required = false) String selector,
            @ToolParam(description = "填写值，FILL 时必填", required = false) String value,
            @ToolParam(description = "最大搜索结果数，默认5", required = false) Integer maxResults,
            @ToolParam(description = "滚动方向 up/down，默认down", required = false) String scrollDirection,
            @ToolParam(description = "滚动距离像素，默认500", required = false) Integer scrollAmount,
            @ToolParam(description = "截图是否返回base64，默认false返回临时文件路径", required = false) Boolean base64) {

        BrowserInput input = new BrowserInput();
        if (StringUtils.hasText(action)) {
            try {
                input.setAction(BrowserInput.Action.valueOf(action.trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                BrowserResult errorResult = new BrowserResult();
                errorResult.setSuccess(false);
                errorResult.setAction(action);
                errorResult.setError("不支持的 action: " + action);
                return errorResult;
            }
        }
        input.setUrl(url);
        input.setQuery(query);
        input.setSelector(selector);
        input.setValue(value);
        if (maxResults != null) input.setMaxResults(maxResults);
        if (scrollDirection != null) input.setScrollDirection(scrollDirection);
        if (scrollAmount != null) input.setScrollAmount(scrollAmount);
        if (base64 != null) input.setBase64(base64);

        return execute(input);
    }

    @Override
    public Map<String, Object> getParameterSchema() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "action", Map.of(
                                "type", "string",
                                "enum", List.of("NAVIGATE", "EXTRACT", "SEARCH", "SCREENSHOT", "CLICK", "FILL", "SCROLL"),
                                "description", "操作类型"
                        ),
                        "url", Map.of(
                                "type", "string",
                                "description", "目标URL，NAVIGATE/EXTRACT/SCREENSHOT 时必填"
                        ),
                        "query", Map.of(
                                "type", "string",
                                "description", "搜索关键词，SEARCH 时必填"
                        ),
                        "selector", Map.of(
                                "type", "string",
                                "description", "CSS选择器，EXTRACT/CLICK/FILL 时必填"
                        ),
                        "value", Map.of(
                                "type", "string",
                                "description", "填写值，FILL 时必填"
                        ),
                        "maxResults", Map.of(
                                "type", "integer",
                                "description", "最大搜索结果数，默认5"
                        ),
                        "scrollDirection", Map.of(
                                "type", "string",
                                "enum", List.of("up", "down"),
                                "description", "滚动方向"
                        ),
                        "scrollAmount", Map.of(
                                "type", "integer",
                                "description", "滚动距离像素，默认500"
                        ),
                        "base64", Map.of(
                                "type", "boolean",
                                "description", "SCREENSHOT 时是否返回 base64，false 返回临时文件路径"
                        )
                ),
                "required", List.of("action")
        );
    }

    @Data
    public static class BrowserInput {
        public enum Action {NAVIGATE, EXTRACT, SEARCH, SCREENSHOT, CLICK, FILL, SCROLL}

        private Action action;
        private String url;
        private String query;
        private String selector;
        private String value;
        private Integer maxResults = 5;
        private String scrollDirection = "down";
        private Integer scrollAmount = 500;
        private boolean base64 = false;
    }

    @Data
    public static class BrowserResult {
        private boolean success;
        private String action;
        private String url;
        private String title;
        private String content;
        private List<RetrievedChunk> searchResults;
        private String screenshotPath;
        private String screenshotBase64;
        private String error;
    }
}

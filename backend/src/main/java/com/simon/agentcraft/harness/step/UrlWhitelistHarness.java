package com.simon.agentcraft.harness.step;

import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;

/**
 * URL 白名单 Harness
 *
 * <p>针对 TechBlogHub 等需要访问外部网页的场景，对输入/执行中的 URL
 * 进行白名单校验，防止 SSRF 与非法域名访问。</p>
 */
@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class UrlWhitelistHarness implements Harness {

    private final TechBlogProperties techBlogProperties;
    private final MetricsService metricsService;

    @Override
    public String name() {
        return "url-whitelist";
    }

    @Override
    public boolean supports(HarnessLevel level) {
        return level == HarnessLevel.PRE_INPUT || level == HarnessLevel.PRE_EXECUTION;
    }

    @Override
    public HarnessDecision evaluate(HarnessContext context) {
        String url = extractUrl(context);
        if (url == null || url.isBlank()) {
            return HarnessDecision.allow("无 URL 需要校验");
        }

        List<String> whitelist = techBlogProperties.getUrlWhitelist();
        if (whitelist == null || whitelist.isEmpty()) {
            log.warn("[UrlWhitelistHarness] 白名单为空，默认拦截所有 URL");
            recordDecision("block", "empty-whitelist");
            return HarnessDecision.block("URL 白名单未配置", "url-whitelist-empty");
        }

        String host = extractHost(url);
        if (host == null) {
            recordDecision("block", "invalid-url");
            return HarnessDecision.block("无法解析 URL 主机名: " + url, "url-whitelist-invalid");
        }

        for (String allowed : whitelist) {
            if (host.equalsIgnoreCase(allowed) || host.endsWith("." + allowed.toLowerCase())) {
                recordDecision("allow", allowed);
                return HarnessDecision.allow("URL 在白名单内: " + host);
            }
        }

        log.warn("[UrlWhitelistHarness] URL 不在白名单内: host={}, url={}", host, url);
        recordDecision("block", host);
        return HarnessDecision.block("URL 不在白名单内: " + host, "url-whitelist-block");
    }

    private String extractUrl(HarnessContext context) {
        Object attr = context.getAttribute("url");
        if (attr instanceof String url) {
            return url;
        }
        String input = context.getInputText();
        if (input != null && (input.startsWith("http://") || input.startsWith("https://"))) {
            return input.trim().split("\\s+")[0];
        }
        return null;
    }

    private String extractHost(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost();
        } catch (Exception e) {
            log.warn("URL 解析失败: {}", url, e);
            return null;
        }
    }

    private void recordDecision(String decision, String host) {
        try {
            metricsService.increment("harness.decision.total", "level", "url-whitelist", "decision", decision, "host", host);
        } catch (Exception ignored) {
            // 指标失败不影响主流程
        }
    }
}

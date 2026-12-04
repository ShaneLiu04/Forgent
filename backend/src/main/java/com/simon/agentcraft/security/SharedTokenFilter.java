package com.simon.agentcraft.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 机器对机器接口的共享令牌校验（Alertmanager webhook、Prometheus 抓取）。
 *
 * <p>这些接口没有用户会话，因此不走 JWT，而是要求 {@code Authorization: Bearer <token>}。
 * 令牌使用常量时间比较；{@code requireConfigured=true} 的规则在令牌未配置时一律拒绝。</p>
 */
@Slf4j
public class SharedTokenFilter extends OncePerRequestFilter {

    public record Rule(String name, List<String> patterns, String token, boolean requireConfigured) {
    }

    private final List<Rule> rules;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public SharedTokenFilter(List<Rule> rules) {
        this.rules = rules;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        for (Rule rule : rules) {
            if (rule.patterns().stream().noneMatch(p -> matcher.match(p, path))) {
                continue;
            }
            if (!StringUtils.hasText(rule.token())) {
                if (rule.requireConfigured()) {
                    reject(response, rule.name() + " 令牌未配置，接口已禁用");
                    return;
                }
                break;
            }
            if (!matches(rule.token(), request.getHeader("Authorization"))) {
                log.warn("[SharedTokenFilter] {} 令牌校验失败: path={}, remote={}", rule.name(), path, request.getRemoteAddr());
                reject(response, "令牌无效");
                return;
            }
            break;
        }
        chain.doFilter(request, response);
    }

    static boolean matches(String expected, String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return false;
        }
        byte[] provided = authorizationHeader.substring(7).trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), provided);
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"" + message + "\"}");
    }
}

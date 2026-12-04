package com.simon.agentcraft.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanBuilder;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;

/**
 * Servlet 链路追踪过滤器
 * 在请求进入时提取 traceparent header，创建 Server Span
 * 在请求离开时结束 Span，记录 HTTP 状态码、响应时间
 * 将 trace-id 写入响应 header（方便前端关联）
 * 记录异常（如果请求抛出异常）
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class TracingFilter implements Filter {

    private final OpenTelemetry openTelemetry;
    private final Tracer tracer;

    private static final TextMapGetter<HttpServletRequest> TEXT_MAP_GETTER = new TextMapGetter<>() {
        @Override
        public String get(HttpServletRequest carrier, String key) {
            return carrier.getHeader(key);
        }

        @Override
        public Iterable<String> keys(HttpServletRequest carrier) {
            Enumeration<String> headerNames = carrier.getHeaderNames();
            if (headerNames == null) {
                return Collections.emptyList();
            }
            return Collections.list(headerNames);
        }
    };

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (!(request instanceof HttpServletRequest req) || !(response instanceof HttpServletResponse res)) {
            chain.doFilter(request, response);
            return;
        }

        // 提取上游 trace context
        Context parentContext = openTelemetry.getPropagators().getTextMapPropagator()
                .extract(Context.current(), req, TEXT_MAP_GETTER);

        String method = req.getMethod();
        String path = req.getRequestURI();
        SpanBuilder spanBuilder = tracer.spanBuilder(method + " " + path)
                .setSpanKind(SpanKind.SERVER)
                .setParent(parentContext);

        // 记录请求属性
        spanBuilder.setAttribute("http.method", method);
        spanBuilder.setAttribute("http.url", req.getRequestURL().toString());
        spanBuilder.setAttribute("http.target", path);
        spanBuilder.setAttribute("http.host", req.getServerName());
        spanBuilder.setAttribute("http.scheme", req.getScheme());
        String clientIp = req.getHeader("X-Forwarded-For");
        if (clientIp == null) {
            clientIp = req.getRemoteAddr();
        }
        spanBuilder.setAttribute("http.client_ip", clientIp);

        Span span = spanBuilder.startSpan();
        long startTime = System.currentTimeMillis();

        try (Scope scope = span.makeCurrent()) {
            // 将 trace-id 写入响应 header，方便前端关联
            String traceId = span.getSpanContext().getTraceId();
            res.setHeader("X-Trace-Id", traceId);

            chain.doFilter(request, response);

        } catch (Exception e) {
            span.setStatus(StatusCode.ERROR, e.getMessage());
            span.recordException(e);
            log.error("[TracingFilter] 请求处理异常: method={}, path={}, traceId={}",
                    method, path, span.getSpanContext().getTraceId(), e);
            throw e;
        } finally {
            int status = res.getStatus();
            span.setAttribute("http.status_code", status);
            if (status >= 400) {
                span.setStatus(StatusCode.ERROR, "HTTP " + status);
            }
            long elapsed = System.currentTimeMillis() - startTime;
            span.setAttribute("http.response_time_ms", elapsed);
            span.end();

            log.debug("[TracingFilter] 请求完成: method={}, path={}, status={}, elapsed={}ms, traceId={}",
                    method, path, status, elapsed, span.getSpanContext().getTraceId());
        }
    }
}

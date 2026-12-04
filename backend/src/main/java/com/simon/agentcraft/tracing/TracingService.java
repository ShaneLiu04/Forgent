package com.simon.agentcraft.tracing;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 链路追踪工具服务
 * 提供创建自定义 Span、添加事件、设置属性、获取 Trace/Span ID 等便捷操作
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TracingService {

    private final Tracer tracer;

    /**
     * 创建自定义 Span
     *
     * @param name Span 名称
     * @param kind Span 类型（SERVER/CLIENT/PRODUCER/CONSUMER/INTERNAL）
     * @return 创建的 Span（调用方需手动结束）
     */
    public Span createSpan(String name, SpanKind kind) {
        return tracer.spanBuilder(name)
                .setSpanKind(kind)
                .startSpan();
    }

    /**
     * 在当前 Span 中添加事件
     *
     * @param eventName 事件名称
     */
    public void addEvent(String eventName) {
        Span currentSpan = Span.current();
        if (currentSpan != null && currentSpan.isRecording()) {
            currentSpan.addEvent(eventName);
            log.debug("[TracingService] 添加事件: eventName={}, traceId={}", eventName, getCurrentTraceId());
        }
    }

    /**
     * 在当前 Span 中设置字符串属性
     *
     * @param key   属性键
     * @param value 属性值
     */
    public void setAttribute(String key, String value) {
        Span currentSpan = Span.current();
        if (currentSpan != null && currentSpan.isRecording()) {
            currentSpan.setAttribute(key, value);
        }
    }

    /**
     * 在当前 Span 中设置整数属性
     *
     * @param key   属性键
     * @param value 属性值
     */
    public void setAttribute(String key, long value) {
        Span currentSpan = Span.current();
        if (currentSpan != null && currentSpan.isRecording()) {
            currentSpan.setAttribute(key, value);
        }
    }

    /**
     * 获取当前 Trace ID
     *
     * @return Trace ID，若当前无有效 Span 则返回空字符串
     */
    public String getCurrentTraceId() {
        SpanContext spanContext = Span.current().getSpanContext();
        if (spanContext.isValid()) {
            return spanContext.getTraceId();
        }
        return "";
    }

    /**
     * 获取当前 Span ID
     *
     * @return Span ID，若当前无有效 Span 则返回空字符串
     */
    public String getCurrentSpanId() {
        SpanContext spanContext = Span.current().getSpanContext();
        if (spanContext.isValid()) {
            return spanContext.getSpanId();
        }
        return "";
    }

    /**
     * 创建带 Scope 的 Span（支持 try-with-resources 自动关闭）
     * 用法：try (TracingService.SpanScope ss = tracingService.createScopedSpan("my-span", SpanKind.INTERNAL)) { ... }
     *
     * @param name Span 名称
     * @param kind Span 类型
     * @return 可自动关闭的 SpanScope
     */
    public SpanScope createScopedSpan(String name, SpanKind kind) {
        Span span = createSpan(name, kind);
        Scope scope = span.makeCurrent();
        return new SpanScope(span, scope);
    }

    /**
     * SpanScope 包装类，支持 try-with-resources 自动关闭 Span 和 Scope
     */
    public record SpanScope(Span span, Scope scope) implements AutoCloseable {
        @Override
        public void close() {
            if (scope != null) {
                scope.close();
            }
            if (span != null) {
                span.end();
            }
        }
    }
}

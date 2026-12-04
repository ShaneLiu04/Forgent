package com.simon.agentcraft.tracing;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Milvus 调用链路追踪（AOP）
 * 拦截 MilvusService 和 VectorRetriever 的公共方法
 * 创建 Span，记录操作类型（search/insert/delete）和耗时
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class MilvusTracingAspect {

    private final Tracer tracer;

    @Around("execution(* com.simon.agentcraft.service.knowledge.MilvusService.*(..)) || " +
            "execution(* com.simon.agentcraft.service.rag.VectorRetriever.*(..))")
    public Object traceMilvusOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getSignature().getDeclaringType().getSimpleName();
        String operation = resolveOperationType(methodName);

        Span span = tracer.spanBuilder("milvus." + operation)
                .setSpanKind(SpanKind.INTERNAL)
                .setAttribute("db.system", "milvus")
                .setAttribute("db.operation", operation)
                .setAttribute("db.statement", className + "." + methodName)
                .startSpan();

        long startTime = System.currentTimeMillis();

        try (Scope scope = span.makeCurrent()) {
            Object result = joinPoint.proceed();
            long elapsed = System.currentTimeMillis() - startTime;

            span.setAttribute("db.response_time_ms", elapsed);
            if (result instanceof List<?> list) {
                span.setAttribute("db.result_count", list.size());
            }
            if (result instanceof Integer count) {
                span.setAttribute("db.result_count", count);
            }

            log.debug("[MilvusTracing] Milvus 操作完成: class={}, operation={}, elapsed={}ms",
                    className, operation, elapsed);
            return result;
        } catch (Exception e) {
            span.setStatus(StatusCode.ERROR, e.getMessage());
            span.recordException(e);
            log.error("[MilvusTracing] Milvus 操作失败: class={}, operation={}, traceId={}",
                    className, operation, span.getSpanContext().getTraceId(), e);
            throw e;
        } finally {
            span.end();
        }
    }

    /**
     * 根据方法名推断操作类型
     */
    private String resolveOperationType(String methodName) {
        if (methodName.contains("search") || methodName.contains("retrieve") || methodName.contains("embed")) {
            return "search";
        } else if (methodName.contains("insert") || methodName.contains("save") || methodName.contains("batchInsert")) {
            return "insert";
        } else if (methodName.contains("delete") || methodName.contains("remove") || methodName.contains("drop")) {
            return "delete";
        } else if (methodName.contains("init") || methodName.contains("create") || methodName.contains("build")) {
            return "schema";
        } else if (methodName.contains("load") || methodName.contains("release")) {
            return "admin";
        }
        return "query";
    }
}

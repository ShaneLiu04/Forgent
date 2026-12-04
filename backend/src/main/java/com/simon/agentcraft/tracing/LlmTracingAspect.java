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
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

/**
 * LLM 调用链路追踪（AOP）
 * 拦截 ChatModel 的 call() 和 stream() 方法
 * 创建 Span，记录模型名称、输入/输出 Token 数、响应时间
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LlmTracingAspect {

    private final Tracer tracer;

    @Around("execution(* org.springframework.ai.chat.model.ChatModel.call(..)) || " +
            "execution(* org.springframework.ai.chat.model.ChatModel.stream(..))")
    public Object traceLlmCall(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = joinPoint.getSignature().getName();

        // 提取 Prompt 和模型名称
        String modelName = "unknown";
        int inputTokens = 0;
        if (joinPoint.getArgs().length > 0 && joinPoint.getArgs()[0] instanceof Prompt prompt) {
            if (prompt.getOptions() != null) {
                modelName = prompt.getOptions().getModel() != null ? prompt.getOptions().getModel() : "default";
            }
            inputTokens = prompt.getInstructions().stream()
                    .mapToInt(m -> m.getText().length() / 2)
                    .sum();
        }

        Span span = tracer.spanBuilder("llm." + methodName)
                .setSpanKind(SpanKind.INTERNAL)
                .setAttribute("llm.model", modelName)
                .setAttribute("llm.operation", methodName)
                .setAttribute("llm.input_tokens", inputTokens)
                .startSpan();

        long startTime = System.currentTimeMillis();

        try (Scope scope = span.makeCurrent()) {
            Object result = joinPoint.proceed();
            long elapsed = System.currentTimeMillis() - startTime;

            span.setAttribute("llm.response_time_ms", elapsed);

            // 估算输出 token 数
            int outputTokens = estimateOutputTokens(result, methodName);
            span.setAttribute("llm.output_tokens", outputTokens);

            log.debug("[LlmTracing] LLM 调用完成: model={}, method={}, inputTokens={}, outputTokens={}, elapsed={}ms",
                    modelName, methodName, inputTokens, outputTokens, elapsed);

            return result;
        } catch (Exception e) {
            span.setStatus(StatusCode.ERROR, e.getMessage());
            span.recordException(e);
            log.error("[LlmTracing] LLM 调用失败: model={}, method={}, traceId={}",
                    modelName, methodName, span.getSpanContext().getTraceId(), e);
            throw e;
        } finally {
            span.end();
        }
    }

    /**
     * 根据返回结果估算输出 token 数
     */
    private int estimateOutputTokens(Object result, String methodName) {
        if (result == null) {
            return 0;
        }
        // call() 返回 ChatResponse
        if (result instanceof org.springframework.ai.chat.model.ChatResponse response) {
            String text = response.getResult().getOutput().getText();
            return text != null ? text.length() / 2 : 0;
        }
        // stream() 返回 Flux，此处无法直接估算，返回 0
        return 0;
    }
}

package com.simon.agentcraft.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapSetter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * RestTemplate 链路追踪拦截器
 * 在 HTTP 请求时注入 traceparent header，记录下游服务调用耗时
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TracingInterceptor implements ClientHttpRequestInterceptor {

    private final OpenTelemetry openTelemetry;
    private final Tracer tracer;

    private static final TextMapSetter<HttpRequest> TEXT_MAP_SETTER = new TextMapSetter<>() {
        @Override
        public void set(HttpRequest carrier, String key, String value) {
            carrier.getHeaders().set(key, value);
        }
    };

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        String method = request.getMethod().name();
        String uri = request.getURI().toString();

        Span span = tracer.spanBuilder(method + " " + uri)
                .setSpanKind(SpanKind.CLIENT)
                .setAttribute("http.method", method)
                .setAttribute("http.url", uri)
                .startSpan();

        long startTime = System.currentTimeMillis();

        try (Scope scope = span.makeCurrent()) {
            // 注入 traceparent header 到下游请求
            openTelemetry.getPropagators().getTextMapPropagator().inject(
                    Context.current(), request, TEXT_MAP_SETTER);

            ClientHttpResponse response = execution.execute(request, body);
            long elapsed = System.currentTimeMillis() - startTime;

            int statusCode = response.getStatusCode().value();
            span.setAttribute("http.status_code", statusCode);
            span.setAttribute("http.response_time_ms", elapsed);
            if (statusCode >= 400) {
                span.setStatus(StatusCode.ERROR, "HTTP " + statusCode);
            }

            log.debug("[TracingInterceptor] 下游调用完成: method={}, uri={}, status={}, elapsed={}ms",
                    method, uri, statusCode, elapsed);

            return response;
        } catch (IOException e) {
            span.setStatus(StatusCode.ERROR, e.getMessage());
            span.recordException(e);
            long elapsed = System.currentTimeMillis() - startTime;
            log.error("[TracingInterceptor] 下游调用失败: method={}, uri={}, elapsed={}ms, traceId={}",
                    method, uri, elapsed, span.getSpanContext().getTraceId(), e);
            throw e;
        } finally {
            span.end();
        }
    }
}

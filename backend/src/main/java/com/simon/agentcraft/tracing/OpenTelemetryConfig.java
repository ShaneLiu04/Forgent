package com.simon.agentcraft.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.api.baggage.propagation.W3CBaggagePropagator;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * OpenTelemetry 手动配置
 * 不依赖 Spring Boot 3.4 的自动配置，显式构建 SdkTracerProvider、OTLP Exporter 和采样策略
 * 支持 W3C Trace Context + Baggage 传播
 */
@Slf4j
@Configuration
public class OpenTelemetryConfig {

    @Value("${opentelemetry.exporter.jaeger.endpoint:http://localhost:4317}")
    private String jaegerEndpoint;

    @Value("${opentelemetry.exporter.jaeger.timeout:10000}")
    private int exporterTimeout;

    @Value("${opentelemetry.tracer.name:agentcraft-claw}")
    private String tracerName;

    @Value("${opentelemetry.tracer.version:1.1.0}")
    private String tracerVersion;

    @Value("${opentelemetry.tracer.sampling.probability:0.1}")
    private double samplingProbability;

    @Value("${opentelemetry.baggage.enabled:true}")
    private boolean baggageEnabled;

    @Bean
    public OpenTelemetry openTelemetry() {
        // 1. 配置 Resource（服务名、版本）
        Resource resource = Resource.getDefault()
                .merge(Resource.builder()
                        .put("service.name", tracerName)
                        .put("service.version", tracerVersion)
                        .build());

        // 2. 配置 OTLP gRPC Span Exporter（导出到 Jaeger 的 4317 端口）
        OtlpGrpcSpanExporter spanExporter = OtlpGrpcSpanExporter.builder()
                .setEndpoint(jaegerEndpoint)
                .setTimeout(Duration.ofMillis(exporterTimeout))
                .build();

        // 3. 配置 Batch Span Processor
        BatchSpanProcessor spanProcessor = BatchSpanProcessor.builder(spanExporter)
                .setScheduleDelay(Duration.ofMillis(1000))
                .setExporterTimeout(Duration.ofMillis(exporterTimeout))
                .build();

        // 4. 配置采样策略：概率采样（默认 10%）
        Sampler sampler = Sampler.traceIdRatioBased(samplingProbability);

        // 5. 配置 SdkTracerProvider
        SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
                .setResource(resource)
                .addSpanProcessor(spanProcessor)
                .setSampler(sampler)
                .build();

        // 6. 配置 ContextPropagators（W3C Trace Context + Baggage）
        TextMapPropagator propagator = TextMapPropagator.composite(
                W3CTraceContextPropagator.getInstance(),
                baggageEnabled ? W3CBaggagePropagator.getInstance() : W3CTraceContextPropagator.getInstance()
        );

        // 7. 组装 OpenTelemetry SDK
        OpenTelemetrySdk openTelemetry = OpenTelemetrySdk.builder()
                .setTracerProvider(tracerProvider)
                .setPropagators(ContextPropagators.create(propagator))
                .build();

        log.info("[OpenTelemetryConfig] OpenTelemetry SDK 初始化完成: " +
                "serviceName={}, serviceVersion={}, jaegerEndpoint={}, samplingProbability={}, baggageEnabled={}",
                tracerName, tracerVersion, jaegerEndpoint, samplingProbability, baggageEnabled);

        // 添加 JVM 关闭钩子，确保 Span 被 flush
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("[OpenTelemetryConfig] 正在关闭 OpenTelemetry SDK...");
            tracerProvider.shutdown();
            spanExporter.shutdown();
        }));

        return openTelemetry;
    }

    @Bean
    public SdkTracerProvider sdkTracerProvider(OpenTelemetry openTelemetry) {
        return ((OpenTelemetrySdk) openTelemetry).getSdkTracerProvider();
    }

    @Bean
    public io.opentelemetry.api.trace.Tracer tracer(OpenTelemetry openTelemetry) {
        return openTelemetry.getTracer(tracerName, tracerVersion);
    }
}

package com.simon.agentcraft.tracing;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapSetter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * RabbitMQ 消息链路追踪工具
 * 发送时注入 traceparent 到消息 header（x-trace-id）
 * 消费时提取 traceparent，创建 Consumer Span，关联生产者 Span 和消费者 Span
 */
@Slf4j
@Component
@ConditionalOnClass(name = "org.springframework.amqp.core.Message")
@RequiredArgsConstructor
public class RabbitMqTracingInterceptor {

    private final OpenTelemetry openTelemetry;
    private final Tracer tracer;

    private static final String TRACE_ID_HEADER = "x-trace-id";

    private static final TextMapSetter<MessageProperties> TEXT_MAP_SETTER = (carrier, key, value) -> {
        carrier.setHeader(key, value);
    };

    private static final TextMapGetter<MessageProperties> TEXT_MAP_GETTER = new TextMapGetter<>() {
        @Override
        public String get(MessageProperties carrier, String key) {
            Object value = carrier.getHeaders().get(key);
            return value != null ? value.toString() : null;
        }

        @Override
        public Iterable<String> keys(MessageProperties carrier) {
            if (carrier.getHeaders() == null) {
                return Collections.emptyList();
            }
            return Collections.unmodifiableSet(carrier.getHeaders().keySet());
        }
    };

    /**
     * 在消息发送前调用，注入 trace context 到消息 header
     * 创建 Producer Span 并关联到当前 trace
     *
     * @param message Spring AMQP Message
     * @return 注入 trace context 后的 Message
     */
    public Message injectTraceContext(Message message) {
        Span span = tracer.spanBuilder("rabbitmq.send")
                .setSpanKind(SpanKind.PRODUCER)
                .setAttribute("messaging.system", "rabbitmq")
                .setAttribute("messaging.destination", message.getMessageProperties().getReceivedExchange() != null ? message.getMessageProperties().getReceivedExchange() : "")
                .setAttribute("messaging.routing_key", message.getMessageProperties().getReceivedRoutingKey() != null ? message.getMessageProperties().getReceivedRoutingKey() : "")
                .startSpan();

        try (Scope scope = span.makeCurrent()) {
            // 注入 trace context 到消息 header
            openTelemetry.getPropagators().getTextMapPropagator()
                    .inject(Context.current(), message.getMessageProperties(), TEXT_MAP_SETTER);
            message.getMessageProperties().setHeader(TRACE_ID_HEADER, span.getSpanContext().getTraceId());
            log.debug("[RabbitMqTracing] 消息发送 trace 注入: traceId={}, exchange={}",
                    span.getSpanContext().getTraceId(), message.getMessageProperties().getReceivedExchange());
        } finally {
            span.end();
        }
        return message;
    }

    /**
     * 在消息消费端调用，提取 trace context 并创建 Consumer Span
     * 关联生产者 Span 和消费者 Span，形成完整链路
     *
     * @param messageProperties Spring AMQP MessageProperties
     * @return Consumer Span（调用方需在消费逻辑结束后手动结束）
     */
    public Span extractAndCreateConsumerSpan(MessageProperties messageProperties) {
        Context parentContext = openTelemetry.getPropagators().getTextMapPropagator()
                .extract(Context.current(), messageProperties, TEXT_MAP_GETTER);

        String exchange = messageProperties.getReceivedExchange() != null ? messageProperties.getReceivedExchange() : "";
        String routingKey = messageProperties.getReceivedRoutingKey() != null ? messageProperties.getReceivedRoutingKey() : "";
        String messageId = messageProperties.getMessageId() != null ? messageProperties.getMessageId() : "";

        Span span = tracer.spanBuilder("rabbitmq.receive")
                .setSpanKind(SpanKind.CONSUMER)
                .setParent(parentContext)
                .setAttribute("messaging.system", "rabbitmq")
                .setAttribute("messaging.destination", exchange)
                .setAttribute("messaging.routing_key", routingKey)
                .setAttribute("messaging.message_id", messageId)
                .startSpan();

        log.debug("[RabbitMqTracing] 消息消费 trace 提取: traceId={}, exchange={}, routingKey={}",
                span.getSpanContext().getTraceId(), exchange, routingKey);
        return span;
    }

    /**
     * 便捷方法：结束 Consumer Span
     *
     * @param span 要结束的 Span
     */
    public void endConsumerSpan(Span span) {
        if (span != null) {
            span.end();
            log.debug("[RabbitMqTracing] Consumer Span 已结束: traceId={}", span.getSpanContext().getTraceId());
        }
    }
}

package com.simon.agentcraft.mq;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.net.ConnectException;
import java.util.LinkedHashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RedisDelayQueueRelayTest {

    private static final String KEY = "mq:delay:" + RabbitMqConfig.QUEUE_DOCUMENT_PARSE;

    private RabbitTemplate rabbit;
    private ZSetOperations<String, Object> zset;
    private RedisDelayQueueRelay relay;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        rabbit = mock(RabbitTemplate.class);
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        zset = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zset);
        relay = new RedisDelayQueueRelay(rabbit, redis);
    }

    @Test
    void dueMessagesAreClaimedAndResent() {
        when(zset.rangeByScore(KEY, 0, 1000L, 0, 50)).thenReturn(new LinkedHashSet<>(List.of("m1", "m2")));
        when(zset.remove(eq(KEY), anyString())).thenReturn(1L);

        int sent = relay.relayKey(RabbitMqConfig.QUEUE_DOCUMENT_PARSE, 1000L);

        assertThat(sent).isEqualTo(2);
        verify(rabbit).convertAndSend(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_DOCUMENT_PARSE, "m1");
        verify(rabbit).convertAndSend(RabbitMqConfig.EXCHANGE_AGENTCRAFT, RabbitMqConfig.QUEUE_DOCUMENT_PARSE, "m2");
    }

    @Test
    void messageClaimedByAnotherInstanceIsSkipped() {
        when(zset.rangeByScore(KEY, 0, 1000L, 0, 50)).thenReturn(new LinkedHashSet<>(List.of("m1")));
        when(zset.remove(KEY, "m1")).thenReturn(0L);

        assertThat(relay.relayKey(RabbitMqConfig.QUEUE_DOCUMENT_PARSE, 1000L)).isZero();
        verifyNoInteractions(rabbit);
    }

    @Test
    void brokerStillDownPutsMessageBackAndStops() {
        when(zset.rangeByScore(KEY, 0, 1000L, 0, 50)).thenReturn(new LinkedHashSet<>(List.of("m1", "m2")));
        when(zset.remove(eq(KEY), anyString())).thenReturn(1L);
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbit).convertAndSend(anyString(), anyString(), eq((Object) "m1"));

        int sent = relay.relayKey(RabbitMqConfig.QUEUE_DOCUMENT_PARSE, 1000L);

        assertThat(sent).isZero();
        verify(zset).add(KEY, "m1", 61_000d);
        verify(zset, never()).remove(KEY, "m2");
    }
}

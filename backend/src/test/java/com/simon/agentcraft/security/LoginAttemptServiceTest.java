package com.simon.agentcraft.security;

import com.simon.agentcraft.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(redis);
    }

    @Test
    void blocksWhenUserFailureCountReachesLimit() {
        when(redis.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn("5");

        assertThatThrownBy(() -> service.checkAllowed("Alice", "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("登录失败次数过多");
    }

    @Test
    void clearsBothUserAndIpKeysAfterSuccessfulLogin() {
        service.clear("Alice", "127.0.0.1");

        verify(redis).delete("auth:login:fail:user:alice");
        verify(redis).delete("auth:login:fail:ip:127.0.0.1");
    }

    @Test
    void normalizesLongAndMixedCaseKeys() {
        assertThat(LoginAttemptService.normalize("  Alice  ")).isEqualTo("alice");
        assertThat(LoginAttemptService.normalize("x".repeat(300))).hasSize(120);
    }
}

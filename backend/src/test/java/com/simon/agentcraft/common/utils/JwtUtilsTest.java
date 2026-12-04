package com.simon.agentcraft.common.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JwtUtils 单元测试
 */
class JwtUtilsTest {

    private static final String SECRET = "my-secret-key-my-secret-key-my-secret-key";

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtils, "expiration", 3600_000L);
    }

    @Test
    void shouldGenerateAndParseToken() {
        String token = jwtUtils.generateToken(100L, "alice", "USER");
        assertNotNull(token);
        assertEquals("alice", jwtUtils.getUsername(token));
        assertEquals(100L, jwtUtils.getUserId(token));
        assertEquals("USER", jwtUtils.getRole(token));
    }

    @Test
    void shouldValidateToken() {
        String token = jwtUtils.generateToken(1L, "bob", "ADMIN");
        assertTrue(jwtUtils.validateToken(token));
    }

    @Test
    void shouldDetectExpiredToken() {
        JwtUtils shortJwt = new JwtUtils();
        ReflectionTestUtils.setField(shortJwt, "secret", SECRET);
        ReflectionTestUtils.setField(shortJwt, "expiration", 1L);
        String token = shortJwt.generateToken(1L, "u", "USER");
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertTrue(shortJwt.isTokenExpired(token));
    }

    @Test
    void shouldTreatMalformedTokenAsExpired() {
        assertTrue(jwtUtils.isTokenExpired("not-a-valid-token"));
    }

    @Test
    void shouldTreatEmptyTokenAsExpired() {
        assertTrue(jwtUtils.isTokenExpired(""));
    }
}

package com.simon.agentcraft.tts;

import com.simon.agentcraft.tts.config.TtsProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * TTS 缓存服务单元测试
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TtsCacheServiceTest {

    @Mock
    private TtsProperties ttsProperties;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private TtsCacheService ttsCacheService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(ttsProperties.getDefaultEngine()).thenReturn("edge");
    }

    @Test
    void testBuildCacheKey() {
        String text = "你好世界";
        String voice = "zh-CN-XiaoxiaoNeural";
        double speed = 1.0;

        String key = ttsCacheService.buildCacheKey(text, voice, speed);
        assertNotNull(key);
        assertEquals(32, key.length()); // MD5 长度为 32 字符

        // 相同输入应生成相同 key
        String key2 = ttsCacheService.buildCacheKey(text, voice, speed);
        assertEquals(key, key2);
    }

    @Test
    void testGetCachedAudioUrl() {
        String cacheKey = "test-cache-key";
        String expectedUrl = "http://minio/test/audio.mp3";

        when(valueOperations.get(anyString())).thenReturn(expectedUrl);

        String url = ttsCacheService.getCachedAudioUrl(cacheKey);
        assertEquals(expectedUrl, url);
    }

    @Test
    void testGetCachedAudioUrl_NotFound() {
        String cacheKey = "missing-key";
        when(valueOperations.get(anyString())).thenReturn(null);

        String url = ttsCacheService.getCachedAudioUrl(cacheKey);
        assertNull(url);
    }

    @Test
    void testBuildCacheKey_DifferentInputs() {
        String key1 = ttsCacheService.buildCacheKey("你好", "voice1", 1.0);
        String key2 = ttsCacheService.buildCacheKey("你好", "voice2", 1.0);
        String key3 = ttsCacheService.buildCacheKey("你好", "voice1", 1.5);

        // 不同输入应生成不同 key
        assertNotEquals(key1, key2);
        assertNotEquals(key1, key3);
    }
}

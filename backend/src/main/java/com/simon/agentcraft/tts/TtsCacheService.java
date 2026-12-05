package com.simon.agentcraft.tts;

import com.simon.agentcraft.tts.config.TtsProperties;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * TTS 缓存服务 - 使用 Redis + MinIO 实现音频缓存
 * 缓存键：tts:md5(text+voice+speed)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TtsCacheService {

    private final TtsProperties ttsProperties;
    private final StringRedisTemplate redisTemplate;
    private final MinioClient minioClient;

    private static final String CACHE_KEY_PREFIX = "tts:cache:";
    private static final String CACHE_URL_PREFIX = "tts:cache:url:";
    private static final String CACHE_DATA_PREFIX = "tts:cache:data:";

    /**
     * 构建缓存键（SHA-256(text+voice+speed)）
     */
    public String buildCacheKey(String text, String voice, Double speed) {
        String raw = text + "|" + voice + "|" + (speed != null ? speed : 1.0);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(digest);
        } catch (NoSuchAlgorithmException e) {
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * 缓存音频结果
     */
    public void cacheAudio(String cacheKey, String audioUrl, byte[] audioData, String format) {
        try {
            // 缓存 URL
            redisTemplate.opsForValue().set(CACHE_URL_PREFIX + cacheKey, audioUrl,
                    ttsProperties.getCacheHours(), TimeUnit.HOURS);
            // 存储音频到 MinIO（短期缓存）
            String objectName = "tts-cache/" + cacheKey + "." + format;
            try (ByteArrayInputStream bais = new ByteArrayInputStream(audioData)) {
                minioClient.putObject(
                    PutObjectArgs.builder()
                        .bucket(ttsProperties.getDefaultEngine())
                        .object(objectName)
                        .stream(bais, audioData.length, -1)
                        .contentType("audio/" + format)
                        .build()
                );
            }
            // 存储元数据
            redisTemplate.opsForValue().set(CACHE_KEY_PREFIX + cacheKey,
                    String.valueOf(audioData.length),
                    ttsProperties.getCacheHours(), TimeUnit.HOURS);
            log.debug("TTS 缓存已保存: cacheKey={}, size={}", cacheKey, audioData.length);
        } catch (Exception e) {
            log.error("TTS 缓存保存失败: cacheKey={}", cacheKey, e);
        }
    }

    /**
     * 获取缓存的音频 URL
     */
    public String getCachedAudioUrl(String cacheKey) {
        return redisTemplate.opsForValue().get(CACHE_URL_PREFIX + cacheKey);
    }

    /**
     * 获取缓存的音频数据
     */
    public byte[] getCachedAudioData(String cacheKey) throws IOException {
        String objectName = "tts-cache/" + cacheKey + ".mp3";
        try (InputStream stream = minioClient.getObject(
                GetObjectArgs.builder()
                    .bucket(ttsProperties.getDefaultEngine())
                    .object(objectName)
                    .build())) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int len;
            while ((len = stream.read(buffer)) != -1) {
                baos.write(buffer, 0, len);
            }
            return baos.toByteArray();
        } catch (Exception e) {
            log.warn("缓存音频数据读取失败: cacheKey={}", cacheKey, e);
            return null;
        }
    }

    /**
     * 获取缓存的音频 base64
     */
    public String getCachedAudioBase64(String cacheKey) throws IOException {
        byte[] data = getCachedAudioData(cacheKey);
        if (data != null) {
            return Base64.getEncoder().encodeToString(data);
        }
        return null;
    }

    /**
     * 使缓存失效
     */
    public void invalidateCache(String cacheKey) {
        redisTemplate.delete(CACHE_URL_PREFIX + cacheKey);
        redisTemplate.delete(CACHE_KEY_PREFIX + cacheKey);
        log.info("TTS 缓存已失效: cacheKey={}", cacheKey);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

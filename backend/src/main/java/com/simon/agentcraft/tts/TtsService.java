package com.simon.agentcraft.tts;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.tts.config.TtsProperties;
import com.simon.agentcraft.tts.dto.TtsRequestDTO;
import com.simon.agentcraft.tts.dto.TtsVoiceDTO;
import com.simon.agentcraft.tts.entity.TtsTask;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.GetObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * TTS 语音合成服务
 * 支持多引擎：Edge-TTS（免费）、CosyVoice（阿里）、DashScope（通义千问）
 */
@Slf4j
@Service
public class TtsService {

    @Value("${minio.endpoint}")
    private String minioEndpoint;

    private final TtsProperties ttsProperties;
    private final TtsCacheService ttsCacheService;
    private final MinioClient minioClient;
    private final AsyncTaskExecutor taskExecutor;

    public TtsService(TtsProperties ttsProperties,
                      TtsCacheService ttsCacheService,
                      MinioClient minioClient,
                      @Qualifier("documentTaskExecutor") AsyncTaskExecutor taskExecutor) {
        this.ttsProperties = ttsProperties;
        this.ttsCacheService = ttsCacheService;
        this.minioClient = minioClient;
        this.taskExecutor = taskExecutor;
    }

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(10))
            .build();

    // 任务存储（内存，生产环境可替换为数据库）
    private final ConcurrentHashMap<Long, TtsTask> taskMap = new ConcurrentHashMap<>();
    // 任务结果等待映射
    private final ConcurrentHashMap<Long, Object> taskWaitMap = new ConcurrentHashMap<>();
    private volatile long taskIdSequence = 1;

    /**
     * 提交语音合成任务
     */
    public TtsTask submitSynthesizeTask(TtsRequestDTO dto) {
        if (dto.getText() == null || dto.getText().trim().isEmpty()) {
            throw new IllegalArgumentException("文本不能为空");
        }
        if (dto.getText().length() > ttsProperties.getMaxTextLength()) {
            throw new IllegalArgumentException("文本长度超过限制：" + ttsProperties.getMaxTextLength());
        }

        Long taskId = taskIdSequence++;
        TtsTask task = new TtsTask();
        task.setId(taskId);
        task.setTaskId(ttsCacheService.buildCacheKey(dto.getText(), dto.getVoice(), dto.getSpeed()));
        task.setText(dto.getText());
        task.setVoice(dto.getVoice());
        task.setSpeed(dto.getSpeed());
        task.setFormat(dto.getFormat());
        task.setEngine(dto.getEngine());
        task.setStatus("pending");

        taskMap.put(taskId, task);
        taskWaitMap.put(taskId, new Object());

        // 异步执行合成
        taskExecutor.submit(() -> {
            try {
                executeSynthesize(task, dto);
            } catch (Exception e) {
                log.error("TTS 合成失败: taskId={}, text={}", taskId, dto.getText().substring(0, Math.min(50, dto.getText().length())), e);
                task.setStatus("failed");
                task.setFailReason(e.getMessage());
            } finally {
                // 唤醒等待线程
                Object lock = taskWaitMap.remove(taskId);
                if (lock != null) {
                    synchronized (lock) {
                        lock.notifyAll();
                    }
                }
            }
        });

        return task;
    }

    /**
     * 执行语音合成（根据引擎路由）
     */
    private void executeSynthesize(TtsTask task, TtsRequestDTO dto) {
        task.setStatus("processing");
        String engine = dto.getEngine() != null ? dto.getEngine() : ttsProperties.getDefaultEngine();

        byte[] audioData;
        switch (engine) {
            case "cosyvoice":
                audioData = synthesizeWithCosyVoice(dto);
                break;
            case "dashscope":
                audioData = synthesizeWithDashScope(dto);
                break;
            case "edge":
            default:
                audioData = synthesizeWithEdgeTts(dto);
                break;
        }

        if (audioData == null || audioData.length == 0) {
            throw new RuntimeException("合成结果为空");
        }

        // 存储到 MinIO
        String objectName = "tts/" + task.getId() + "." + dto.getFormat();
        try (ByteArrayInputStream bais = new ByteArrayInputStream(audioData)) {
            minioClient.putObject(
                PutObjectArgs.builder()
                    .bucket(ttsProperties.getDefaultEngine())
                    .object(objectName)
                    .stream(bais, audioData.length, -1)
                    .contentType(getContentType(dto.getFormat()))
                    .build()
            );
        } catch (Exception e) {
            log.error("MinIO 上传失败", e);
            throw new RuntimeException("音频存储失败: " + e.getMessage());
        }
        
        String audioUrl = minioEndpoint + "/" + ttsProperties.getDefaultEngine() + "/" + objectName;

        task.setAudioUrl(audioUrl);
        task.setAudioSize((long) audioData.length);
        task.setStatus("completed");

        // 缓存结果
        ttsCacheService.cacheAudio(task.getTaskId(), audioUrl, audioData, dto.getFormat());

        log.info("TTS 合成完成: taskId={}, engine={}, size={} bytes", task.getId(), engine, audioData.length);
    }

    /**
     * Edge-TTS 合成（免费，微软 Edge 在线 TTS）
     */
    private byte[] synthesizeWithEdgeTts(TtsRequestDTO dto) {
        try {
            // 使用 SSML 格式请求
            String ssml = buildSsml(dto.getText(), dto.getVoice(), dto.getSpeed(), dto.getPitch());
            String requestBody = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"zh-CN\">" + ssml + "</speak>";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ttsProperties.getEdge().getEndpoint()))
                    .header("Content-Type", "application/ssml+xml")
                    .header("X-Microsoft-OutputFormat", getEdgeOutputFormat(dto.getFormat()))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                return response.body();
            }
            log.error("Edge-TTS 请求失败: status={}, body={}", response.statusCode(),
                    new String(response.body(), StandardCharsets.UTF_8));
            throw new RuntimeException("Edge-TTS 请求失败: " + response.statusCode());
        } catch (Exception e) {
            log.error("Edge-TTS 合成异常", e);
            throw new RuntimeException("Edge-TTS 合成失败: " + e.getMessage(), e);
        }
    }

    /**
     * CosyVoice 合成（阿里）
     */
    private byte[] synthesizeWithCosyVoice(TtsRequestDTO dto) {
        try {
            String jsonBody = JSON.toJSONString(Map.of(
                    "model", ttsProperties.getCosy().getModel(),
                    "input", Map.of("text", dto.getText()),
                    "voice", dto.getVoice(),
                    "speed", dto.getSpeed()
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ttsProperties.getCosy().getApiUrl()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + ttsProperties.getCosy().getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                return response.body();
            }
            log.error("CosyVoice 请求失败: status={}", response.statusCode());
            throw new RuntimeException("CosyVoice 请求失败: " + response.statusCode());
        } catch (Exception e) {
            log.error("CosyVoice 合成异常", e);
            throw new RuntimeException("CosyVoice 合成失败: " + e.getMessage(), e);
        }
    }

    /**
     * DashScope 合成（通义千问 TTS）
     */
    private byte[] synthesizeWithDashScope(TtsRequestDTO dto) {
        try {
            String jsonBody = JSON.toJSONString(Map.of(
                    "model", ttsProperties.getDashscope().getModel(),
                    "input", Map.of("text", dto.getText()),
                    "parameters", Map.of(
                            "voice", dto.getVoice(),
                            "speed", dto.getSpeed(),
                            "format", dto.getFormat()
                    )
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ttsProperties.getDashscope().getApiUrl()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + ttsProperties.getDashscope().getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                return response.body();
            }
            log.error("DashScope TTS 请求失败: status={}", response.statusCode());
            throw new RuntimeException("DashScope TTS 请求失败: " + response.statusCode());
        } catch (Exception e) {
            log.error("DashScope TTS 合成异常", e);
            throw new RuntimeException("DashScope TTS 合成失败: " + e.getMessage(), e);
        }
    }

    /**
     * SSE 流式语音合成
     */
    public void streamSynthesize(String text, String voice, Double speed, String format, String engine, SseEmitter emitter) {
        taskExecutor.submit(() -> {
            try {
                TtsRequestDTO dto = new TtsRequestDTO();
                dto.setText(text);
                dto.setVoice(voice);
                dto.setSpeed(speed);
                dto.setFormat(format);
                dto.setEngine(engine);
                dto.setStream(true);

                // 获取音频数据并分块发送
                byte[] audioData = synthesizeWithEdgeTts(dto);
                int chunkSize = ttsProperties.getStreamBufferSizeKb() * 1024;
                for (int i = 0; i < audioData.length; i += chunkSize) {
                    int end = Math.min(i + chunkSize, audioData.length);
                    byte[] chunk = java.util.Arrays.copyOfRange(audioData, i, end);
                    String base64Chunk = java.util.Base64.getEncoder().encodeToString(chunk);
                    emitter.send(SseEmitter.event()
                            .name("chunk")
                            .data(JSON.toJSONString(Map.of(
                                    "chunk", base64Chunk,
                                    "index", i / chunkSize,
                                    "isLast", end >= audioData.length
                            ))));
                }
                emitter.send(SseEmitter.event().name("done").data("{}"));
                emitter.complete();
            } catch (Exception e) {
                log.error("流式 TTS 合成失败", e);
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage()));
                } catch (IOException ioErr) {
                    log.debug("[TtsService] 发送错误事件失败: {}", ioErr.getMessage());
                }
                emitter.completeWithError(e);
            }
        });
    }

    /**
     * 获取可用语音列表
     */
    public List<TtsVoiceDTO> getAvailableVoices(String engine, String locale) {
        List<TtsVoiceDTO> voices = new ArrayList<>();
        // 预置中文语音列表
        voices.add(new TtsVoiceDTO("zh-CN-XiaoxiaoNeural", "晓晓", "zh-CN", "中文(普通话)", "female", "narrator", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-YunyangNeural", "云扬", "zh-CN", "中文(普通话)", "male", "assistant", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-XiaoyiNeural", "小艺", "zh-CN", "中文(普通话)", "female", "child", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-YunjianNeural", "云健", "zh-CN", "中文(普通话)", "male", "senior", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-XiaochenNeural", "晓晨", "zh-CN", "中文(普通话)", "female", "customer-service", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-YunxiNeural", "云希", "zh-CN", "中文(普通话)", "male", "narrator", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-YunxiNeural2", "云希(多风格)", "zh-CN", "中文(普通话)", "male", "narrator", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-liaoning-XiaobeiNeural", "晓北(东北)", "zh-CN", "中文(东北)", "female", "narrator", "edge"));
        voices.add(new TtsVoiceDTO("zh-CN-shaanxi-XiaoniNeural", "晓妮(陕西)", "zh-CN", "中文(陕西)", "female", "narrator", "edge"));

        // 根据引擎和语言过滤
        if (engine != null) {
            voices.removeIf(v -> !engine.equals(v.getEngine()));
        }
        if (locale != null) {
            voices.removeIf(v -> !v.getLocale().startsWith(locale));
        }
        return voices;
    }

    /**
     * 根据任务 ID 获取任务
     */
    public TtsTask getTaskById(Long taskId) {
        return taskMap.get(taskId);
    }

    /**
     * 等待并获取 base64 结果
     */
    public String waitAndGetBase64(Long taskId, long timeoutMs) {
        Object lock = taskWaitMap.get(taskId);
        if (lock == null) {
            return null;
        }
        synchronized (lock) {
            try {
                lock.wait(timeoutMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        TtsTask task = taskMap.get(taskId);
        if (task == null || !"completed".equals(task.getStatus())) {
            return null;
        }
        try {
            byte[] data = ttsCacheService.getCachedAudioData(task.getTaskId());
            if (data != null) {
                return java.util.Base64.getEncoder().encodeToString(data);
            }
        } catch (IOException e) {
            log.error("读取缓存失败", e);
        }
        return null;
    }

    // 辅助方法
    private String buildSsml(String text, String voice, Double speed, Integer pitch) {
        double rate = (speed != null ? speed : 1.0) * 100;
        int pitchValue = pitch != null ? pitch : 0;
        return "<voice name=\"" + voice + "\">" +
                "<prosody rate=\"" + rate + "%\" pitch=\"" + pitchValue + "Hz\">" +
                text + "</prosody></voice>";
    }

    private String getEdgeOutputFormat(String format) {
        return switch (format.toLowerCase()) {
            case "mp3" -> "audio-24khz-48kbitrate-mono-mp3";
            case "wav" -> "riff-24khz-16bit-mono-pcm";
            case "ogg" -> "ogg-24khz-16bit-mono-opus";
            case "aac" -> "aac-24khz-48kbitrate-mono-aac";
            default -> "audio-24khz-48kbitrate-mono-mp3";
        };
    }

    private String getContentType(String format) {
        return switch (format.toLowerCase()) {
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "aac" -> "audio/aac";
            default -> "audio/mpeg";
        };
    }
}

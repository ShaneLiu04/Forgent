package com.simon.agentcraft.tts;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.tts.config.TtsProperties;
import com.simon.agentcraft.tts.dto.TtsRequestDTO;
import com.simon.agentcraft.tts.dto.TtsVoiceDTO;
import com.simon.agentcraft.tts.entity.TtsTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * TTS 语音合成 API 控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/tts")
@RequiredArgsConstructor
public class TtsController {

    private final TtsService ttsService;
    private final TtsCacheService ttsCacheService;
    private final TtsProperties ttsProperties;

    /**
     * 文本转语音（返回音频 URL 或 base64）
     */
    @PostMapping("/synthesize")
    public ResponseEntity<?> synthesize(@Valid @RequestBody TtsRequestDTO dto) {
        if (!ttsProperties.isEnabled()) {
            return ResponseEntity.ok(Result.error("TTS 功能未启用"));
        }

        // 检查缓存
        String cacheKey = ttsCacheService.buildCacheKey(dto.getText(), dto.getVoice(), dto.getSpeed());
        String cachedUrl = ttsCacheService.getCachedAudioUrl(cacheKey);
        if (cachedUrl != null) {
            log.info("TTS 缓存命中: cacheKey={}", cacheKey);
            if ("base64".equals(dto.getReturnType())) {
                try {
                    String base64 = ttsCacheService.getCachedAudioBase64(cacheKey);
                    return ResponseEntity.ok(Result.success(Map.of(
                            "base64", base64,
                            "format", dto.getFormat(),
                            "cached", true
                    )));
                } catch (IOException e) {
                    log.error("读取缓存音频失败", e);
                }
            }
            return ResponseEntity.ok(Result.success(Map.of(
                    "url", cachedUrl,
                    "format", dto.getFormat(),
                    "cached", true
            )));
        }

        // 异步合成
        TtsTask task = ttsService.submitSynthesizeTask(dto);
        if ("base64".equals(dto.getReturnType())) {
            // 等待结果并返回 base64
            String base64 = ttsService.waitAndGetBase64(task.getId(), 30000);
            return ResponseEntity.ok(Result.success(Map.of(
                    "base64", base64,
                    "format", dto.getFormat(),
                    "cached", false,
                    "taskId", task.getId()
            )));
        }

        return ResponseEntity.ok(Result.success(Map.of(
                "url", task.getAudioUrl(),
                "format", dto.getFormat(),
                "cached", false,
                "taskId", task.getId()
        )));
    }

    /**
     * 获取可用语音列表
     */
    @GetMapping("/voices")
    public ResponseEntity<?> getVoices(
            @RequestParam(required = false) String engine,
            @RequestParam(required = false) String locale) {
        if (!ttsProperties.isEnabled()) {
            return ResponseEntity.ok(Result.error("TTS 功能未启用"));
        }
        List<TtsVoiceDTO> voices = ttsService.getAvailableVoices(engine, locale);
        return ResponseEntity.ok(Result.success(voices));
    }

    /**
     * SSE 流式语音合成
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestParam String text,
            @RequestParam(required = false, defaultValue = "zh-CN-XiaoxiaoNeural") String voice,
            @RequestParam(required = false, defaultValue = "1.0") Double speed,
            @RequestParam(required = false, defaultValue = "mp3") String format,
            @RequestParam(required = false, defaultValue = "edge") String engine) {

        SseEmitter emitter = new SseEmitter(120000L);
        if (!ttsProperties.isEnabled()) {
            try {
                emitter.send(SseEmitter.event().name("error").data(JSON.toJSONString(Result.error("TTS 功能未启用"))));
                emitter.complete();
            } catch (IOException e) {
                log.error("SSE 发送失败", e);
            }
            return emitter;
        }

        ttsService.streamSynthesize(text, voice, speed, format, engine, emitter);
        return emitter;
    }

    /**
     * 查询任务状态
     */
    @GetMapping("/task/{taskId}")
    public ResponseEntity<?> getTaskStatus(@PathVariable Long taskId) {
        TtsTask task = ttsService.getTaskById(taskId);
        if (task == null) {
            return ResponseEntity.ok(Result.error("任务不存在"));
        }
        return ResponseEntity.ok(Result.success(task));
    }

    /**
     * 检查 TTS 功能是否启用
     */
    @GetMapping("/enabled")
    public ResponseEntity<?> isEnabled() {
        return ResponseEntity.ok(Result.success(ttsProperties.isEnabled()));
    }
}

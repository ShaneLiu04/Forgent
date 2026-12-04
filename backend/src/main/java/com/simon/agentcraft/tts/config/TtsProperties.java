package com.simon.agentcraft.tts.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * TTS 语音合成配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "tts")
public class TtsProperties {

    /**
     * 是否启用 TTS（默认关闭）
     */
    private boolean enabled = false;

    /**
     * 默认引擎：edge / cosyvoice / dashscope
     */
    private String defaultEngine = "edge";

    /**
     * 默认语音 ID
     */
    private String defaultVoice = "zh-CN-XiaoxiaoNeural";

    /**
     * 默认语速
     */
    private double defaultSpeed = 1.0;

    /**
     * 默认输出格式
     */
    private String defaultFormat = "mp3";

    /**
     * 缓存时间（小时）
     */
    private int cacheHours = 24;

    /**
     * 最大文本长度（字符）
     */
    private int maxTextLength = 5000;

    /**
     * 流式输出缓冲区大小（KB）
     */
    private int streamBufferSizeKb = 64;

    /**
     * Edge-TTS 配置
     */
    private EdgeTts edge = new EdgeTts();

    /**
     * CosyVoice 配置
     */
    private CosyVoice cosy = new CosyVoice();

    /**
     * DashScope 配置
     */
    private DashScope dashscope = new DashScope();

    @Data
    public static class EdgeTts {
        private String endpoint = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud";
        private String voiceListUrl = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list";
        private List<String> trustedClientToken = new ArrayList<>();
    }

    @Data
    public static class CosyVoice {
        private String apiUrl = "https://dashscope.aliyuncs.com/api/v1/services/audio/cosyvoice/synthesis";
        private String apiKey = "";
        private String model = "cosyvoice-v1";
    }

    @Data
    public static class DashScope {
        private String apiUrl = "https://dashscope.aliyuncs.com/api/v1/services/audio/tts";
        private String apiKey = "";
        private String model = "speech-synthesis";
    }
}

package com.simon.agentcraft.tts.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * TTS 语音合成请求 DTO
 */
@Data
public class TtsRequestDTO {

    /**
     * 待合成文本（最大 5000 字符）
     */
    @NotBlank(message = "文本不能为空")
    private String text;

    /**
     * 语音 ID（如 zh-CN-XiaoxiaoNeural）
     */
    private String voice = "zh-CN-XiaoxiaoNeural";

    /**
     * 语速（0.5 - 2.0，默认 1.0）
     */
    private Double speed = 1.0;

    /**
     * 输出格式：mp3 / wav / ogg / aac
     */
    private String format = "mp3";

    /**
     * 音量（0.0 - 1.0，默认 1.0）
     */
    private Double volume = 1.0;

    /**
     * 音调（-20 - 20，默认 0）
     */
    private Integer pitch = 0;

    /**
     * 引擎类型：edge / cosyvoice / dashscope
     */
    private String engine = "edge";

    /**
     * 是否流式输出
     */
    private Boolean stream = false;

    /**
     * 返回格式：url / base64
     */
    private String returnType = "url";
}

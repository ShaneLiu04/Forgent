package com.simon.agentcraft.tts.dto;

import lombok.Data;

/**
 * 可用语音列表 DTO
 */
@Data
public class TtsVoiceDTO {

    /**
     * 语音 ID
     */
    private String voiceId;

    /**
     * 语音名称
     */
    private String name;

    /**
     * 语言（如 zh-CN）
     */
    private String locale;

    /**
     * 语言描述
     */
    private String localeDescription;

    /**
     * 性别：male / female
     */
    private String gender;

    /**
     * 角色类型：narrator / assistant / customer-service / child / senior
     */
    private String role;

    /**
     * 支持风格列表
     */
    private String styles;

    /**
     * 所属引擎
     */
    private String engine;

    /**
     * 示例音频 URL
     */
    private String sampleUrl;

    public TtsVoiceDTO(String voiceId, String name, String locale, String localeDescription, String gender, String role, String engine) {
        this.voiceId = voiceId;
        this.name = name;
        this.locale = locale;
        this.localeDescription = localeDescription;
        this.gender = gender;
        this.role = role;
        this.engine = engine;
    }

    public TtsVoiceDTO() {}
}

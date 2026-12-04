package com.simon.agentcraft.watermark.dto;

import lombok.Data;

/**
 * 文本水印请求 DTO
 */
@Data
public class TextWatermarkRequest {

    /**
     * 原始文本
     */
    private String text;

    /**
     * 水印内容（如用户 ID）
     */
    private String watermark;
}

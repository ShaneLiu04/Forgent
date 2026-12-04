package com.simon.agentcraft.watermark.dto;

import lombok.Data;

/**
 * 文本水印请求/响应 DTO
 */
@Data
public class TextWatermarkDTO {

    /**
     * 原始文本
     */
    private String text;

    /**
     * 用户 ID（水印标识）
     */
    private String userId;

    /**
     * 水印模式：visible / invisible
     */
    private String mode = "invisible";

    /**
     * 水印强度（0-100，默认 50）
     */
    private Integer strength = 50;

    // 响应字段

    /**
     * 带水印的文本
     */
    private String watermarkedText;

    /**
     * 提取出的水印信息
     */
    private String extractedWatermark;

    /**
     * 是否检测到水印
     */
    private Boolean watermarkDetected;
}

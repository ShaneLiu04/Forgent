package com.simon.agentcraft.watermark.dto;

import lombok.Data;

/**
 * 图片水印请求/响应 DTO
 */
@Data
public class ImageWatermarkDTO {

    /**
     * 图片 base64 数据
     */
    private String imageBase64;

    /**
     * 用户 ID（水印标识）
     */
    private String userId;

    /**
     * 水印模式：visible / invisible
     */
    private String mode = "invisible";

    /**
     * 水印强度（0-100）
     */
    private Integer strength = 50;

    // 响应字段

    /**
     * 带水印的图片 base64
     */
    private String watermarkedImageBase64;

    /**
     * 提取出的水印信息
     */
    private String extractedWatermark;

    /**
     * 是否检测到水印
     */
    private Boolean watermarkDetected;

    /**
     * 输出格式：png / jpg
     */
    private String outputFormat = "png";
}

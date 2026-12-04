package com.simon.agentcraft.watermark.dto;

import lombok.Data;

/**
 * 图片水印请求 DTO
 */
@Data
public class ImageWatermarkRequest {

    /**
     * Base64 编码的图片数据
     */
    private String imageBase64;

    /**
     * 水印内容
     */
    private String watermark;

    /**
     * 内容类型（默认 image/png）
     */
    private String contentType = "image/png";
}

package com.simon.agentcraft.watermark.dto;

import lombok.Data;

import java.util.Map;

/**
 * C2PA 内容凭证 DTO
 */
@Data
public class C2paMetadataDTO {

    /**
     * 内容类型：text / image / audio / video
     */
    private String contentType;

    /**
     * 内容数据（base64）
     */
    private String contentBase64;

    /**
     * 生成模型名称
     */
    private String model;

    /**
     * 生成时间（ISO 8601）
     */
    private String generationTime;

    /**
     * 用户 ID
     */
    private String userId;

    /**
     * 租户 ID
     */
    private String tenantId;

    /**
     * 生成参数（温度、prompt 等）
     */
    private Map<String, Object> generationParams;

    /**
     * 自定义声明字段
     */
    private Map<String, Object> assertions;

    // 响应字段

    /**
     * 签名后的内容（base64）
     */
    private String signedContentBase64;

    /**
     * 验证结果：true / false
     */
    private Boolean verifyResult;

    /**
     * 验证详细信息
     */
    private Map<String, Object> verifyDetails;

    /**
     * 签名时间戳
     */
    private String signatureTimestamp;
}

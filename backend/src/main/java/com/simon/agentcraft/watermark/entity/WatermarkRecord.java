package com.simon.agentcraft.watermark.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldFill;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 水印记录实体
 */
@Data
@TableName("watermark_record")
public class WatermarkRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 水印类型：text / image / c2pa
     */
    private String watermarkType;

    /**
     * 内容类型：text / image / audio / video
     */
    private String contentType;

    /**
     * 内容哈希（用于溯源）
     */
    private String contentHash;

    /**
     * 用户 ID（水印标识）
     */
    private String userId;

    /**
     * 租户 ID
     */
    private String tenantId;

    /**
     * 生成模型
     */
    private String generationModel;

    /**
     * 生成时间
     */
    private LocalDateTime generationTime;

    /**
     * 生成参数（JSON）
     */
    private String generationParams;

    /**
     * 水印数据（JSON）
     */
    private String watermarkData;

    /**
     * C2PA 签名数据
     */
    private String c2paSignature;

    /**
     * 是否验证通过
     */
    private Boolean verifyResult;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    public WatermarkRecord() {}

    public WatermarkRecord(String watermarkType, String contentType, String userId) {
        this.watermarkType = watermarkType;
        this.contentType = contentType;
        this.userId = userId;
        this.generationTime = LocalDateTime.now();
    }
}

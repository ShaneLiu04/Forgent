package com.simon.agentcraft.multimodal.entity;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 多模态消息实体
 * 支持文本 + 图片（URL 或 Base64）混合输入
 */
@Data
public class MultimodalMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 消息角色：user / assistant / system */
    private String role;

    /** 文本内容 */
    private String text;

    /** 图片 URL 列表（外部地址或 MinIO 预签名 URL） */
    private List<String> imageUrls;

    /** 图片 Base64 列表（前端直传时使用） */
    private List<String> imageBase64s;

    /** 消息创建时间戳 */
    private Long timestamp;

    public MultimodalMessage() {}

    public MultimodalMessage(String role, String text) {
        this.role = role;
        this.text = text;
        this.timestamp = System.currentTimeMillis();
    }

    public MultimodalMessage(String role, String text, List<String> imageUrls) {
        this.role = role;
        this.text = text;
        this.imageUrls = imageUrls;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * 判断是否包含图片输入
     */
    public boolean hasImages() {
        return (imageUrls != null && !imageUrls.isEmpty())
                || (imageBase64s != null && !imageBase64s.isEmpty());
    }

    /**
     * 获取所有图片源（URL 优先，Base64 兜底）
     */
    public List<String> getAllImageSources() {
        if (imageUrls != null && !imageUrls.isEmpty()) {
            return imageUrls;
        }
        return imageBase64s;
    }
}

package com.simon.agentcraft.multimodal.dto;

import com.simon.agentcraft.multimodal.entity.MultimodalMessage;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * 多模态聊天请求 DTO
 */
@Data
public class MultimodalChatRequest {

    /** 会话 ID（可选，为空则创建新会话） */
    private Long conversationId;

    /** 用户问题文本 */
    @NotBlank(message = "问题文本不能为空")
    private String text;

    /** 图片 URL 列表（外部地址或 MinIO 预签名 URL） */
    private List<String> imageUrls;

    /** 图片 Base64 列表（前端直传时使用） */
    private List<String> imageBase64s;

    /** 指定知识库 ID 列表（逗号分隔或数组） */
    private List<Long> kbIds;

    /** 用户画像补充信息 */
    private String userProfile;

    /** 历史消息上下文（用于多轮对话） */
    private List<MultimodalMessage> history;

    /** 是否启用 OCR 提取（默认 true） */
    private Boolean enableOcr = true;

    /** 是否启用多模态检索（默认 true） */
    private Boolean enableVisualRetrieval = true;

    /** 是否流式输出（默认 true） */
    private Boolean stream = true;
}

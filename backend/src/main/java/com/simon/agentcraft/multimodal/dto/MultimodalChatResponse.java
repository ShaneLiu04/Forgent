package com.simon.agentcraft.multimodal.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 多模态聊天响应 DTO
 */
@Data
public class MultimodalChatResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 响应类型：text / image_reference / error / done */
    private String type;

    /** 文本内容 */
    private String text;

    /** 引用的图片索引（对应请求中的图片列表） */
    private List<Integer> referencedImageIndices;

    /** 检索到的来源切片 */
    private List<RetrievalSource> sources;

    /** OCR 提取结果（调试用） */
    private OcrDebugInfo ocrDebug;

    /** 会话 ID */
    private Long conversationId;

    /** 消息 ID */
    private Long messageId;

    /** 完成标记 */
    private Boolean done;

    public MultimodalChatResponse() {}

    public static MultimodalChatResponse text(String text) {
        MultimodalChatResponse r = new MultimodalChatResponse();
        r.setType("text");
        r.setText(text);
        return r;
    }

    public static MultimodalChatResponse done(Long conversationId) {
        MultimodalChatResponse r = new MultimodalChatResponse();
        r.setType("done");
        r.setDone(true);
        r.setConversationId(conversationId);
        return r;
    }

    public static MultimodalChatResponse error(String message) {
        MultimodalChatResponse r = new MultimodalChatResponse();
        r.setType("error");
        r.setText(message);
        return r;
    }

    // ==================== 内部子结构 ====================

    @Data
    public static class RetrievalSource implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 来源 ID */
        private String id;

        /** 来源内容 */
        private String content;

        /** 来源类型：text / image / hybrid */
        private String sourceType;

        /** 相似度得分 */
        private float score;

        /** 知识库 ID */
        private Long knowledgeBaseId;

        /** 来源文档名 */
        private String sourceName;

        /** 页码 */
        private Integer pageNumber;

        /** 图片向量对应的原始文件路径（仅 image 类型） */
        private String imagePath;
    }

    @Data
    public static class OcrDebugInfo implements Serializable {
        private static final long serialVersionUID = 1L;

        /** OCR 提取文本 */
        private String extractedText;

        /** 置信度 */
        private float confidence;

        /** 识别耗时 ms */
        private Long elapsedMs;
    }
}

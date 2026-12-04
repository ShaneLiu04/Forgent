package com.simon.agentcraft.multimodal.ocr;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * OCR 识别结果封装
 */
@Data
public class OcrResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 提取的完整文本 */
    private String text;

    /** 文本块列表（含位置信息） */
    private List<TextBlock> blocks;

    /** 平均置信度（0-100） */
    private float confidence;

    /** 识别耗时 ms */
    private Long elapsedMs;

    /** 原始图片宽度 */
    private Integer imageWidth;

    /** 原始图片高度 */
    private Integer imageHeight;

    /** 是否成功 */
    private boolean success;

    /** 错误信息 */
    private String errorMessage;

    public static OcrResult success(String text, float confidence, long elapsedMs) {
        OcrResult result = new OcrResult();
        result.setSuccess(true);
        result.setText(text);
        result.setConfidence(confidence);
        result.setElapsedMs(elapsedMs);
        return result;
    }

    public static OcrResult failure(String errorMessage) {
        OcrResult result = new OcrResult();
        result.setSuccess(false);
        result.setErrorMessage(errorMessage);
        return result;
    }

    // ==================== 文本块（含边界框） ====================

    @Data
    public static class TextBlock implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 文本内容 */
        private String text;

        /** 置信度 */
        private float confidence;

        /** 边界框（左、上、宽、高） */
        private BoundingBox boundingBox;
    }

    @Data
    public static class BoundingBox implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 左上角 X */
        private int x;

        /** 左上角 Y */
        private int y;

        /** 宽度 */
        private int width;

        /** 高度 */
        private int height;
    }
}

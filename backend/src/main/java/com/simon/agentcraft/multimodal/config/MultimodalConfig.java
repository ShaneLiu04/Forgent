package com.simon.agentcraft.multimodal.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 多模态模块配置
 *
 * <p>从 application.yml 读取 multimodal.* 前缀配置，统一管理 OCR、多模态模型、Milvus 集合等参数。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "multimodal")
public class MultimodalConfig {

    // ==================== OCR 配置 ====================

    /** OCR 引擎：OLLAMA / TESSERACT / MOCK */
    private String ocrEngine = "OLLAMA";

    /** Ollama 服务地址 */
    private String ocrOllamaUrl = "http://localhost:11434";

    /** Ollama OCR 模型名称 */
    private String ocrOllamaModel = "llava";

    /** OCR 超时（秒） */
    private int ocrTimeoutSeconds = 60;

    // ==================== 多模态 Embedding 配置 ====================

    /** 多模态模型服务类型：OLLAMA / CUSTOM_API */
    private String embeddingEngine = "OLLAMA";

    /** 多模态模型服务地址 */
    private String embeddingModelUrl = "http://localhost:11434";

    /** 多模态模型名称（如 llava, qwen-vl） */
    private String embeddingModelName = "llava";

    /** 向量维度（与 Milvus 配置一致，默认 1024） */
    private int embeddingDimension = 1024;

    // ==================== Milvus 配置 ====================

    /** 多模态专用 Collection 名称 */
    private String milvusCollectionName = "multimodal_kb";

    /** 向量维度 */
    private int milvusDimension = 1024;

    /** 分片数 */
    private int milvusShardsNum = 2;

    /** 索引类型参数 */
    private String milvusIndexParam = "{\"M\": 16, \"efConstruction\": 64}";

    // ==================== 图片处理配置 ====================

    /** 图片上传最大大小（MB） */
    private int maxImageSizeMb = 10;

    /** 图片上传临时目录 */
    private String uploadTempDir = "/tmp/multimodal";

    /** 图片索引并发线程数 */
    private int indexConcurrency = 4;

    // ==================== 检索融合配置 ====================

    /** 文本检索 Top-K */
    private int textRetrieveTopK = 10;

    /** 视觉检索 Top-K */
    private int visualRetrieveTopK = 10;

    /** 最终融合结果数量 */
    private int fusionResultCount = 10;

    /** 视觉检索权重（0-1，0 表示纯文本，1 表示纯视觉） */
    private float visualWeight = 0.3f;
}

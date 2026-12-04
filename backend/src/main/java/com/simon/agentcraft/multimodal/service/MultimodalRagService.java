package com.simon.agentcraft.multimodal.service;

import com.simon.agentcraft.multimodal.config.MultimodalConfig;
import com.simon.agentcraft.multimodal.dto.MultimodalChatRequest;
import com.simon.agentcraft.multimodal.dto.MultimodalChatResponse;
import com.simon.agentcraft.multimodal.embedding.MultimodalEmbeddingService;
import com.simon.agentcraft.multimodal.ocr.OcrResult;
import com.simon.agentcraft.multimodal.ocr.OcrService;
import com.simon.agentcraft.retrieval.ContextCompressor;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.service.rag.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;

/**
 * 多模态 RAG 核心服务
 *
 * <p>融合流程：
 * <ol>
 *   <li>接收用户图片/PDF，先 OCR 提取文字</li>
 *   <li>文字走现有 RAG 七步链（Vector + BM25 + RRF + Rerank + Compression）</li>
 *   <li>图片走多模态 embedding 存入 Milvus 专用 collection（multimodal_kb）</li>
 *   <li>最终融合文本检索与视觉检索结果，统一排序后送入 LLM</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultimodalRagService {

    private final OcrService ocrService;
    private final MultimodalEmbeddingService embeddingService;
    private final MultimodalImageIndexService imageIndexService;
    private final MultimodalConfig config;
    private final MinioService minioService;

    // 现有 RAG 七步链组件
    private final VectorRetriever vectorRetriever;
    private final BM25Retriever bm25Retriever;
    private final RRFFusion rrfFusion;
    private final CrossEncoderReranker reranker;
    private final ContextCompressor contextCompressor;

    /**
     * 多模态 RAG 检索与融合
     *
     * @param request 多模态请求
     * @return 融合后的检索来源列表
     */
    public List<MultimodalChatResponse.RetrievalSource> retrieve(MultimodalChatRequest request) {
        long start = System.currentTimeMillis();

        String textQuery = request.getText();
        List<String> images = mergeImageSources(request);

        // === 并行执行：文本 RAG + 视觉检索 ===
        ExecutorService executor = new ThreadPoolExecutor(
                2, 4, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(16),
                new ThreadPoolExecutor.CallerRunsPolicy());

        Future<List<RetrievedChunk>> textFuture = null;
        Future<List<MultimodalImageIndexService.SearchResult>> visualFuture = null;

        try {
            // 1. 文本检索（始终执行）
            textFuture = executor.submit(() -> retrieveText(textQuery, request.getKbIds()));

            // 2. 视觉检索（当有图片且启用时）
            if (!images.isEmpty() && Boolean.TRUE.equals(request.getEnableVisualRetrieval())) {
                visualFuture = executor.submit(() -> retrieveVisual(images, request.getKbIds()));
            }

            List<RetrievedChunk> textChunks = textFuture != null ? textFuture.get() : List.of();
            List<MultimodalImageIndexService.SearchResult> visualResults =
                    visualFuture != null ? visualFuture.get() : List.of();

            // === 融合排序 ===
            List<MultimodalChatResponse.RetrievalSource> fused = fuseResults(textChunks, visualResults);

            log.info("[MultimodalRagService] 检索完成，耗时 {}ms，文本={}条，视觉={}条，融合={}条",
                    System.currentTimeMillis() - start,
                    textChunks.size(), visualResults.size(), fused.size());

            return fused;

        } catch (Exception e) {
            log.error("[MultimodalRagService] 检索异常", e);
            return List.of();
        } finally {
            executor.shutdown();
        }
    }

    /**
     * OCR 提取 + 图片向量化索引（知识库图片文件批量处理）
     *
     * @param knowledgeBaseId 知识库 ID
     * @param imageBase64     图片 Base64
     * @param imagePath       图片存储路径
     * @param sourceName      来源文档名
     * @param pageNumber      页码
     * @return 向量 ID
     */
    public String indexImage(Long knowledgeBaseId, String imageBase64,
                              String imagePath, String sourceName, int pageNumber) {
        long start = System.currentTimeMillis();

        // 1. OCR 提取文字
        OcrResult ocrResult = ocrService.recognize(imageBase64, "image/png");
        String ocrText = ocrResult.isSuccess() ? ocrResult.getText() : "";

        // 2. 插入多模态向量库
        String vectorId = imageIndexService.insertImageVector(
                knowledgeBaseId, imagePath, imageBase64, ocrText, sourceName, pageNumber);

        log.info("[MultimodalRagService] 图片索引完成，耗时 {}ms，OCR 文本长度={}",
                System.currentTimeMillis() - start, ocrText.length());
        return vectorId;
    }

    /**
     * 批量索引图片
     */
    public List<String> indexImagesBatch(List<MultimodalImageIndexService.ImageVectorInput> inputs) {
        return imageIndexService.insertImageVectorsBatch(inputs);
    }

    /**
     * 获取 OCR 结果（用于调试）
     */
    public OcrResult extractOcr(String imageBase64) {
        return ocrService.recognize(imageBase64, "image/png");
    }

    // ==================== 私有方法 ====================

    /**
     * 合并图片源（URL + Base64）
     */
    private List<String> mergeImageSources(MultimodalChatRequest request) {
        List<String> sources = new ArrayList<>();
        if (request.getImageUrls() != null) {
            sources.addAll(request.getImageUrls());
        }
        if (request.getImageBase64s() != null) {
            sources.addAll(request.getImageBase64s());
        }
        return sources;
    }

    /**
     * 文本检索：走现有 RAG 七步链
     */
    private List<RetrievedChunk> retrieveText(String query, List<Long> kbIds) {
        try {
            // 简化版：直接使用 VectorRetriever 和 BM25Retriever，然后 RRF 融合
            List<RetrievedChunk> vectorResults = vectorRetriever.retrieve(query, null, kbIds, config.getTextRetrieveTopK());
            List<RetrievedChunk> bm25Results = bm25Retriever.retrieve(query, null, kbIds, config.getTextRetrieveTopK());

            // RRF 融合
            List<RetrievedChunk> fused = rrfFusion.fuse(vectorResults, bm25Results, config.getTextRetrieveTopK());

            // Cross-Encoder 重排序
            List<RetrievedChunk> reranked = reranker.rerank(query, fused, config.getTextRetrieveTopK());

            // 上下文压缩
            return contextCompressor.compress(reranked, query, 2000);
        } catch (Exception e) {
            log.error("[MultimodalRagService] 文本检索异常", e);
            return List.of();
        }
    }

    /**
     * 视觉检索：多模态 embedding + Milvus 向量检索
     */
    private List<MultimodalImageIndexService.SearchResult> retrieveVisual(List<String> images, List<Long> kbIds) {
        try {
            if (images.isEmpty()) {
                return List.of();
            }
            // 取第一张图片作为查询（多图时取平均值或分别检索后融合）
            String firstImage = images.get(0);
            // 去除 URL 前缀，提取 base64 数据
            String base64 = extractBase64FromUrlOrRaw(firstImage);

            List<Float> queryVector = embeddingService.embedImage(base64);
            return imageIndexService.search(queryVector, kbIds, config.getVisualRetrieveTopK());
        } catch (Exception e) {
            log.error("[MultimodalRagService] 视觉检索异常", e);
            return List.of();
        }
    }

    /**
     * 融合文本检索与视觉检索结果
     */
    private List<MultimodalChatResponse.RetrievalSource> fuseResults(
            List<RetrievedChunk> textChunks,
            List<MultimodalImageIndexService.SearchResult> visualResults) {

        List<MultimodalChatResponse.RetrievalSource> sources = new ArrayList<>();

        // 文本结果
        for (RetrievedChunk chunk : textChunks) {
            MultimodalChatResponse.RetrievalSource s = new MultimodalChatResponse.RetrievalSource();
            s.setId(chunk.getId());
            s.setContent(chunk.getContent());
            s.setSourceType("text");
            s.setScore(chunk.getRerankScore() > 0 ? chunk.getRerankScore() : chunk.getScore());
            s.setKnowledgeBaseId(chunk.getKnowledgeBaseId());
            s.setSourceName(chunk.getSourceName());
            s.setPageNumber(chunk.getPageNumber());
            sources.add(s);
        }

        // 视觉结果
        for (MultimodalImageIndexService.SearchResult vr : visualResults) {
            MultimodalChatResponse.RetrievalSource s = new MultimodalChatResponse.RetrievalSource();
            s.setId(vr.getId());
            s.setContent(vr.getOcrText());
            s.setSourceType("image");
            s.setScore(vr.getScore());
            s.setKnowledgeBaseId(vr.getKnowledgeBaseId());
            s.setSourceName(vr.getSourceName());
            s.setPageNumber(vr.getPageNumber());
            s.setImagePath(vr.getImagePath());
            sources.add(s);
        }

        // 按得分排序并截取前 N 条
        sources.sort((a, b) -> Float.compare(b.getScore(), a.getScore()));
        int limit = Math.min(config.getFusionResultCount(), sources.size());
        return sources.subList(0, limit);
    }

    /**
     * 从 URL 或 raw base64 提取纯 base64 数据
     */
    private String extractBase64FromUrlOrRaw(String source) {
        if (source.startsWith("data:image")) {
            int commaIdx = source.indexOf(',');
            return commaIdx > 0 ? source.substring(commaIdx + 1) : source;
        }
        if (source.startsWith("http://") || source.startsWith("https://")) {
            // 下载图片并转 base64（简化：直接返回空，生产环境需实现下载）
            log.warn("[MultimodalRagService] URL 图片下载暂未实现，source={}", source);
            return "";
        }
        return source; // 假设已经是纯 base64
    }
}

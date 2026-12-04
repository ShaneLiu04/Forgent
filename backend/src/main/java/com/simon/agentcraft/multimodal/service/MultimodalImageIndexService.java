package com.simon.agentcraft.multimodal.service;

import com.simon.agentcraft.config.MilvusClientPool;
import com.simon.agentcraft.multimodal.config.MultimodalConfig;
import com.simon.agentcraft.multimodal.embedding.MultimodalEmbeddingService;
import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.DataType;
import io.milvus.grpc.MutationResult;
import io.milvus.grpc.SearchResults;
import io.milvus.param.*;
import io.milvus.param.collection.*;
import io.milvus.param.dml.*;
import io.milvus.param.index.*;
import io.milvus.response.SearchResultsWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 多模态图片向量索引服务
 *
 * <p>负责多模态图片向量的 Milvus 插入、查询、删除，以及 Collection 初始化。
 * 使用独立的 Collection（如 multimodal_kb），与文本知识库解耦。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultimodalImageIndexService {

    private final MilvusClientPool milvusClientPool;
    private final MultimodalEmbeddingService embeddingService;
    private final MultimodalConfig config;

    /**
     * 初始化多模态图片向量 Collection
     */
    public void initCollection() {
        String collectionName = config.getMilvusCollectionName();
        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            R<Boolean> hasCollection = milvusClient.hasCollection(
                    HasCollectionParam.newBuilder().withCollectionName(collectionName).build());

            if (Boolean.TRUE.equals(hasCollection.getData())) {
                log.info("[MultimodalImageIndexService] Collection 已存在: {}", collectionName);
                return;
            }

            int dimension = config.getMilvusDimension();

            // 定义字段
            FieldType idField = FieldType.newBuilder()
                    .withName("id")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(64)
                    .withPrimaryKey(true)
                    .withAutoID(false)
                    .build();

            FieldType embeddingField = FieldType.newBuilder()
                    .withName("embedding")
                    .withDataType(DataType.FloatVector)
                    .withDimension(dimension)
                    .build();

            FieldType kbIdField = FieldType.newBuilder()
                    .withName("knowledge_base_id")
                    .withDataType(DataType.Int64)
                    .build();

            FieldType imagePathField = FieldType.newBuilder()
                    .withName("image_path")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(512)
                    .build();

            FieldType ocrTextField = FieldType.newBuilder()
                    .withName("ocr_text")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(4096)
                    .build();

            FieldType sourceNameField = FieldType.newBuilder()
                    .withName("source_name")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(256)
                    .build();

            FieldType pageNumberField = FieldType.newBuilder()
                    .withName("page_number")
                    .withDataType(DataType.Int64)
                    .build();

            // 创建 Collection
            CreateCollectionParam createParam = CreateCollectionParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withDescription("AgentCraft-Claw 多模态图片向量库")
                    .withShardsNum(config.getMilvusShardsNum())
                    .addFieldType(idField)
                    .addFieldType(embeddingField)
                    .addFieldType(kbIdField)
                    .addFieldType(imagePathField)
                    .addFieldType(ocrTextField)
                    .addFieldType(sourceNameField)
                    .addFieldType(pageNumberField)
                    .build();

            R<RpcStatus> createResult = milvusClient.createCollection(createParam);
            if (createResult.getStatus() != R.Status.Success.getCode()) {
                throw new RuntimeException("多模态 Collection 创建失败: " + createResult.getMessage());
            }

            // 创建 HNSW 索引
            CreateIndexParam indexParam = CreateIndexParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withFieldName("embedding")
                    .withIndexType(IndexType.HNSW)
                    .withMetricType(MetricType.COSINE)
                    .withExtraParam(config.getMilvusIndexParam())
                    .build();
            milvusClient.createIndex(indexParam);

            // 加载到内存
            milvusClient.loadCollection(
                    LoadCollectionParam.newBuilder().withCollectionName(collectionName).build());

            log.info("[MultimodalImageIndexService] Collection 创建成功: {}", collectionName);
        } catch (Exception e) {
            log.error("[MultimodalImageIndexService] Collection 初始化失败", e);
            throw new RuntimeException("多模态向量库初始化失败", e);
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    /**
     * 插入单条图片向量记录
     *
     * @param knowledgeBaseId 知识库 ID
     * @param imagePath       图片存储路径（MinIO 对象名）
     * @param imageBase64     图片 Base64（用于生成 embedding）
     * @param ocrText         OCR 提取的文本
     * @param sourceName      来源文档名
     * @param pageNumber      页码（PDF 截图时有效）
     * @return 向量 ID
     */
    public String insertImageVector(Long knowledgeBaseId, String imagePath,
                                     String imageBase64, String ocrText,
                                     String sourceName, int pageNumber) {
        List<String> ids = insertImageVectorsBatch(
                List.of(new ImageVectorInput(knowledgeBaseId, imagePath, imageBase64, ocrText, sourceName, pageNumber)));
        return ids.isEmpty() ? null : ids.get(0);
    }

    /**
     * 批量插入图片向量
     */
    public List<String> insertImageVectorsBatch(List<ImageVectorInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return List.of();
        }

        String collectionName = config.getMilvusCollectionName();
        List<String> ids = new ArrayList<>();
        List<List<Float>> vectors = new ArrayList<>();
        List<Long> kbIds = new ArrayList<>();
        List<String> imagePaths = new ArrayList<>();
        List<String> ocrTexts = new ArrayList<>();
        List<String> sourceNames = new ArrayList<>();
        List<Long> pageNumbers = new ArrayList<>();

        for (ImageVectorInput input : inputs) {
            List<Float> embedding;
            try {
                embedding = embeddingService.embedImageWithText(input.imageBase64, input.ocrText);
            } catch (MultimodalEmbeddingService.MultimodalEmbeddingException e) {
                log.warn("[MultimodalImageIndexService] 跳过无法向量化的图片 source={} page={}: {}",
                        input.sourceName, input.pageNumber, e.getMessage());
                continue;
            }
            String id = UUID.randomUUID().toString().replace("-", "");

            ids.add(id);
            vectors.add(embedding);
            kbIds.add(input.knowledgeBaseId);
            imagePaths.add(nullToEmpty(input.imagePath));
            ocrTexts.add(nullToEmpty(truncate(input.ocrText, 4000)));
            sourceNames.add(nullToEmpty(input.sourceName));
            pageNumbers.add((long) input.pageNumber);
        }

        if (ids.isEmpty()) {
            return List.of();
        }

        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            InsertParam insertParam = InsertParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withFields(Arrays.asList(
                            new InsertParam.Field("id", ids),
                            new InsertParam.Field("embedding", vectors),
                            new InsertParam.Field("knowledge_base_id", kbIds),
                            new InsertParam.Field("image_path", imagePaths),
                            new InsertParam.Field("ocr_text", ocrTexts),
                            new InsertParam.Field("source_name", sourceNames),
                            new InsertParam.Field("page_number", pageNumbers)
                    ))
                    .build();

            R<MutationResult> result = milvusClient.insert(insertParam);
            if (result.getStatus() != R.Status.Success.getCode()) {
                throw new RuntimeException("多模态向量插入失败: " + result.getMessage());
            }
            log.info("[MultimodalImageIndexService] 批量插入 {}/{} 条图片向量", ids.size(), inputs.size());
            return ids;
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    /**
     * 向量语义检索
     *
     * @param queryVector 查询向量
     * @param kbIds       知识库过滤（null 表示不限）
     * @param topK        返回数量
     * @return 检索结果
     */
    public List<SearchResult> search(List<Float> queryVector, List<Long> kbIds, int topK) {
        String collectionName = config.getMilvusCollectionName();
        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            String expr = buildKbFilterExpr(kbIds);

            SearchParam searchParam = SearchParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withVectors(List.of(queryVector))
                    .withVectorFieldName("embedding")
                    .withTopK(topK)
                    .withExpr(expr != null ? expr : "")
                    .withParams("{\"nprobe\": 16}")
                    .withConsistencyLevel(ConsistencyLevelEnum.EVENTUALLY)
                    .addOutField("knowledge_base_id")
                    .addOutField("image_path")
                    .addOutField("ocr_text")
                    .addOutField("source_name")
                    .addOutField("page_number")
                    .build();

            R<SearchResults> result = milvusClient.search(searchParam);
            if (result.getStatus() != R.Status.Success.getCode()) {
                log.warn("[MultimodalImageIndexService] 检索失败: {}", result.getMessage());
                return List.of();
            }

            return parseSearchResults(result.getData());
        } catch (Exception e) {
            log.error("[MultimodalImageIndexService] 向量检索异常", e);
            return List.of();
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    /**
     * 按知识库 ID 删除所有向量
     */
    public void deleteByKnowledgeBaseId(Long knowledgeBaseId) {
        String collectionName = config.getMilvusCollectionName();
        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            String expr = "knowledge_base_id == " + knowledgeBaseId;
            DeleteParam deleteParam = DeleteParam.newBuilder()
                    .withCollectionName(collectionName)
                    .withExpr(expr)
                    .build();
            milvusClient.delete(deleteParam);
            log.info("[MultimodalImageIndexService] 已删除知识库 {} 的多模态向量", knowledgeBaseId);
        } catch (Exception e) {
            log.warn("[MultimodalImageIndexService] 删除失败: {}", e.getMessage());
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    // ==================== 私有工具方法 ====================

    private String buildKbFilterExpr(List<Long> kbIds) {
        if (kbIds == null || kbIds.isEmpty()) {
            return null;
        }
        if (kbIds.size() == 1) {
            return "knowledge_base_id == " + kbIds.get(0);
        }
        StringBuilder sb = new StringBuilder("knowledge_base_id in [");
        for (int i = 0; i < kbIds.size(); i++) {
            sb.append(kbIds.get(i));
            if (i < kbIds.size() - 1) sb.append(", ");
        }
        sb.append("]");
        return sb.toString();
    }

    private List<SearchResult> parseSearchResults(SearchResults searchResults) {
        List<SearchResult> results = new ArrayList<>();
        if (searchResults == null) {
            return results;
        }
        SearchResultsWrapper wrapper = new SearchResultsWrapper(searchResults.getResults());
        try {
            List<SearchResultsWrapper.IDScore> idScores = wrapper.getIDScore(0);
            for (SearchResultsWrapper.IDScore idScore : idScores) {
                Map<String, Object> fields = idScore.getFieldValues();
                SearchResult r = new SearchResult();
                r.setId(idScore.getStrID());
                r.setScore((float) idScore.getScore());
                r.setKnowledgeBaseId(getLong(fields, "knowledge_base_id"));
                r.setImagePath(getString(fields, "image_path"));
                r.setOcrText(getString(fields, "ocr_text"));
                r.setSourceName(getString(fields, "source_name"));
                r.setPageNumber(getInt(fields, "page_number"));
                results.add(r);
            }
        } catch (Exception e) {
            log.warn("[MultimodalImageIndexService] 解析检索结果失败: {}", e.getMessage());
        }
        return results;
    }

    private String getString(Map<String, Object> fields, String key) {
        Object val = fields.get(key);
        return val != null ? val.toString() : "";
    }

    private Long getLong(Map<String, Object> fields, String key) {
        Object val = fields.get(key);
        if (val instanceof Number) return ((Number) val).longValue();
        return null;
    }

    private Integer getInt(Map<String, Object> fields, String key) {
        Object val = fields.get(key);
        if (val instanceof Number) return ((Number) val).intValue();
        return 0;
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() > maxLen ? s.substring(0, maxLen) : s;
    }

    // ==================== DTO ====================

    @lombok.Data
    public static class ImageVectorInput {
        private Long knowledgeBaseId;
        private String imagePath;
        private String imageBase64;
        private String ocrText;
        private String sourceName;
        private int pageNumber;

        public ImageVectorInput(Long knowledgeBaseId, String imagePath, String imageBase64,
                                String ocrText, String sourceName, int pageNumber) {
            this.knowledgeBaseId = knowledgeBaseId;
            this.imagePath = imagePath;
            this.imageBase64 = imageBase64;
            this.ocrText = ocrText;
            this.sourceName = sourceName;
            this.pageNumber = pageNumber;
        }
    }

    @lombok.Data
    public static class SearchResult {
        private String id;
        private float score;
        private Long knowledgeBaseId;
        private String imagePath;
        private String ocrText;
        private String sourceName;
        private int pageNumber;
    }
}

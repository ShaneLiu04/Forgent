package com.simon.agentcraft.techblog.index;

import com.simon.agentcraft.config.MilvusClientPool;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.index.CreateIndexParam;
import io.milvus.param.partition.CreatePartitionParam;
import io.milvus.response.DescCollResponseWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.apache.commons.lang3.StringUtils;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * TechBlogHub 向量索引服务
 *
 * <p>管理独立 collection `tech_blog_articles`，将博客正文切片向量化后写入 Milvus。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TechBlogIndexService {

    private static final String COLLECTION_NAME = "tech_blog_articles";
    private static final String PARTITION_NAME = "default";
    private static final int CHUNK_SIZE = 512;
    private static final int CHUNK_OVERLAP = 100;
    private static final int MAX_CONTENT_LENGTH = 4000;

    private final MilvusClientPool milvusClientPool;
    private final EmbeddingModel embeddingModel;

    @Value("${milvus.dimension:1024}")
    private Integer dimension;

    @Value("${tech-blog.index.auto-init:true}")
    private boolean autoInit;

    @PostConstruct
    public void init() {
        if (!autoInit) {
            log.info("[TechBlogIndexService] 测试环境跳过 Milvus collection 自动初始化");
            return;
        }
        ensureCollection();
    }

    /**
     * 将文章正文切片并写入向量库，返回主向量 ID
     */
    public String indexArticle(Long articleId, Long sourceId, String content, String publishDate, List<String> tags) {
        if (!StringUtils.isNotBlank(content)) {
            return null;
        }
        try {
            List<TextChunk> chunks = splitContent(content);
            if (chunks.isEmpty()) {
                return null;
            }

            String primaryVectorId = null;
            List<String> ids = new ArrayList<>();
            List<List<Float>> vectors = new ArrayList<>();
            List<Long> articleIds = new ArrayList<>();
            List<Long> sourceIds = new ArrayList<>();
            List<String> contents = new ArrayList<>();
            List<String> tagStrs = new ArrayList<>();
            List<String> dates = new ArrayList<>();

            for (TextChunk chunk : chunks) {
                String vectorId = UUID.randomUUID().toString().replace("-", "");
                if (primaryVectorId == null) {
                    primaryVectorId = vectorId;
                }
                ids.add(vectorId);
                vectors.add(embed(chunk.text));
                articleIds.add(articleId);
                sourceIds.add(sourceId);
                contents.add(StringUtils.abbreviate(chunk.text, MAX_CONTENT_LENGTH));
                tagStrs.add(tags != null ? String.join(",", tags) : "");
                dates.add(StringUtils.defaultString(publishDate, ""));
            }

            MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
            try {
                io.milvus.param.dml.InsertParam insertParam = io.milvus.param.dml.InsertParam.newBuilder()
                        .withCollectionName(COLLECTION_NAME)
                        .withPartitionName(PARTITION_NAME)
                        .withFields(java.util.Arrays.asList(
                                new io.milvus.param.dml.InsertParam.Field("id", ids),
                                new io.milvus.param.dml.InsertParam.Field("embedding", vectors),
                                new io.milvus.param.dml.InsertParam.Field("article_id", articleIds),
                                new io.milvus.param.dml.InsertParam.Field("source_id", sourceIds),
                                new io.milvus.param.dml.InsertParam.Field("content", contents),
                                new io.milvus.param.dml.InsertParam.Field("tags", tagStrs),
                                new io.milvus.param.dml.InsertParam.Field("publish_date", dates)
                        ))
                        .build();

                milvusClient.insert(insertParam);
                log.info("[TechBlogIndexService] 文章 {} 已索引，共 {} 个切片", articleId, chunks.size());
                return primaryVectorId;
            } finally {
                milvusClientPool.returnClient(milvusClient);
            }
        } catch (Exception e) {
            log.error("[TechBlogIndexService] 索引文章失败: articleId={}", articleId, e);
            return null;
        }
    }

    /**
     * 删除文章的向量
     */
    public void deleteByArticleId(Long articleId) {
        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            String expr = "article_id == " + articleId;
            io.milvus.param.dml.DeleteParam deleteParam = io.milvus.param.dml.DeleteParam.newBuilder()
                    .withCollectionName(COLLECTION_NAME)
                    .withExpr(expr)
                    .build();
            milvusClient.delete(deleteParam);
            log.info("[TechBlogIndexService] 已删除文章 {} 的向量", articleId);
        } catch (Exception e) {
            log.error("[TechBlogIndexService] 删除向量失败: articleId={}", articleId, e);
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    private void ensureCollection() {
        MilvusServiceClient milvusClient = milvusClientPool.borrowClient();
        try {
            boolean exists = milvusClient.hasCollection(HasCollectionParam.newBuilder()
                    .withCollectionName(COLLECTION_NAME).build()).getData();
            if (exists) {
                return;
            }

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
            FieldType articleIdField = FieldType.newBuilder()
                    .withName("article_id")
                    .withDataType(DataType.Int64)
                    .build();
            FieldType sourceIdField = FieldType.newBuilder()
                    .withName("source_id")
                    .withDataType(DataType.Int64)
                    .build();
            FieldType contentField = FieldType.newBuilder()
                    .withName("content")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(MAX_CONTENT_LENGTH)
                    .build();
            FieldType tagsField = FieldType.newBuilder()
                    .withName("tags")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(200)
                    .build();
            FieldType dateField = FieldType.newBuilder()
                    .withName("publish_date")
                    .withDataType(DataType.VarChar)
                    .withMaxLength(20)
                    .build();

            CreateCollectionParam createParam = CreateCollectionParam.newBuilder()
                    .withCollectionName(COLLECTION_NAME)
                    .withFieldTypes(List.of(idField, embeddingField, articleIdField, sourceIdField,
                            contentField, tagsField, dateField))
                    .build();
            milvusClient.createCollection(createParam);

            CreateIndexParam indexParam = CreateIndexParam.newBuilder()
                    .withCollectionName(COLLECTION_NAME)
                    .withFieldName("embedding")
                    .withIndexType(IndexType.HNSW)
                    .withMetricType(MetricType.COSINE)
                    .withExtraParam("{\"M\": 16, \"efConstruction\": 64}")
                    .build();
            milvusClient.createIndex(indexParam);

            milvusClient.loadCollection(LoadCollectionParam.newBuilder()
                    .withCollectionName(COLLECTION_NAME).build());
            log.info("[TechBlogIndexService] 已创建 collection: {}", COLLECTION_NAME);
        } catch (Exception e) {
            log.error("[TechBlogIndexService] collection 初始化失败", e);
        } finally {
            milvusClientPool.returnClient(milvusClient);
        }
    }

    private List<TextChunk> splitContent(String content) {
        List<TextChunk> chunks = new ArrayList<>();
        int start = 0;
        while (start < content.length()) {
            int end = Math.min(start + CHUNK_SIZE, content.length());
            chunks.add(new TextChunk(content.substring(start, end)));
            if (end == content.length()) break;
            start = end - CHUNK_OVERLAP;
        }
        return chunks;
    }

    private List<Float> embed(String text) {
        float[] raw = embeddingModel.embed(text);
        List<Float> floats = new ArrayList<>(raw.length);
        for (float f : raw) {
            floats.add(f);
        }
        return floats;
    }

    private record TextChunk(String text) {
    }

    // 兼容类，避免额外依赖
}

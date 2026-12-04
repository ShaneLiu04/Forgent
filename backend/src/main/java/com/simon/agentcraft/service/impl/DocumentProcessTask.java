package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.service.rag.KnowledgeBaseChangedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.KbChunk;
import com.simon.agentcraft.entity.KbDocumentVersion;
import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.mapper.KbChunkMapper;
import com.simon.agentcraft.mapper.KbDocumentVersionMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.knowledge.DocumentExtractor;
import com.simon.agentcraft.service.knowledge.MilvusService;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.service.knowledge.TextChunker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 文档异步处理任务（独立组件，避免 @Async 自调用 AOP 代理失效问题）
 * <p>
 * 支持版本化、增量更新与向量 ID 回填：
 * <ul>
 *   <li>每次上传/更新生成一个 {@link KbDocumentVersion}</li>
 *   <li>按 content hash 对比旧版本切片，仅对变更部分重建向量</li>
 *   <li>将 Milvus 返回的 vector_id 回填到 kb_chunk，支持按 ID 精确删除</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentProcessTask {

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KbChunkMapper kbChunkMapper;
    private final KbDocumentVersionMapper versionMapper;
    private final MilvusService milvusService;
    private final MinioService minioService;
    private final DocumentExtractor documentExtractor;
    private final TextChunker textChunker;
    private final EmbeddingModel embeddingModel;
    private final MetricsService metricsService;

    private ApplicationEventPublisher eventPublisher;

    @Autowired
    void setEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    private void publishKnowledgeBaseChanged(Long knowledgeBaseId) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new KnowledgeBaseChangedEvent(knowledgeBaseId));
        }
    }

    @Value("${upload.path:uploads}")
    private String uploadPath;

    // 阿里云 text-embedding-v3 单批上限为 10
    private static final int EMBED_BATCH_SIZE = 10;

    /** 同一知识库并发处理去重锁（JVM 级别，防止重复提交或重复处理） */
    private final Set<Long> processingIds = Collections.newSetFromMap(new ConcurrentHashMap<>());

    /**
     * 异步文档处理流水线（指定版本）
     */
    @Async("documentTaskExecutor")
    public void process(Long knowledgeBaseId, Long versionId) {
        if (!processingIds.add(knowledgeBaseId)) {
            log.warn("[DocumentProcessTask] 知识库 id={} 正在处理中，忽略重复任务", knowledgeBaseId);
            return;
        }

        long start = System.currentTimeMillis();
        try {
            KnowledgeBase kb = knowledgeBaseMapper.selectById(knowledgeBaseId);
            if (kb == null) {
                log.error("[DocumentProcessTask] 文档处理启动失败：找不到记录 id={}", knowledgeBaseId);
                return;
            }
            // 如果已经是 ready 且不是失败重试，避免重复处理
            if ("ready".equals(kb.getStatus())) {
                log.info("[DocumentProcessTask] 知识库 id={} 已处于 ready 状态，跳过", knowledgeBaseId);
                return;
            }
            KbDocumentVersion version = versionMapper.selectById(versionId);
            if (version == null) {
                log.error("[DocumentProcessTask] 版本不存在: versionId={}", versionId);
                markFailed(kb, "版本记录不存在");
                return;
            }
            doProcess(kb, version, start);
        } finally {
            processingIds.remove(knowledgeBaseId);
        }
    }

    private void doProcess(KnowledgeBase kb, KbDocumentVersion version, long start) {
        Long knowledgeBaseId = kb.getId();
        Long versionId = version.getId();
        try {
            // 更新状态为 processing
            kb.setStatus("processing");
            kb.setErrorMsg(null);
            knowledgeBaseMapper.updateById(kb);
            version.setStatus("processing");
            versionMapper.updateById(version);

            // 1. 读取文件流（优先本地，本地不存在则回退 MinIO）
            InputStream fileStream = openFileStream(version.getFileUrl());
            if (fileStream == null) {
                throw new RuntimeException("文件不存在: " + version.getFileUrl());
            }

            // 2. 按文件类型提取文本并做结构感知切分（PDF 保留页码）
            List<TextChunker.TextChunk> chunks;
            try (InputStream is = fileStream) {
                chunks = extractAndChunk(kb, version, is);
            }
            if (chunks.isEmpty()) {
                throw new RuntimeException("文档切片结果为空");
            }

            // 3. 增量更新：与上一版本对比，仅处理变更切片
            IncrementalDiff diff = computeIncrementalDiff(knowledgeBaseId, versionId, chunks);

            // 4. 删除旧版本中移除的向量与切片
            if (!diff.removedVectorIds().isEmpty()) {
                milvusService.deleteByVectorIds(diff.removedVectorIds());
                kbChunkMapper.deleteBatchIds(diff.removedChunkIds());
            }

            // 5. 同步写入新增 kb_chunk，供中文关键词/BM25 检索使用
            persistNewChunks(diff.newChunks(), versionId);

            // 6. 批量向量化新增切片
            List<List<Float>> embeddings = batchEmbed(diff.newChunks());

            // 7. 写入 Milvus 并回填 vector_id
            if (!diff.newChunks().isEmpty()) {
                List<String> vectorIds = milvusService.insertVectors(diff.newChunks(), embeddings);
                backfillVectorIds(diff.newChunkEntities(), vectorIds);
            }

            // 8. 更新版本与知识库状态
            version.setChunkCount(diff.keptChunks().size() + diff.newChunks().size());
            version.setStatus("published");
            version.setEffectiveTime(java.time.LocalDateTime.now());
            versionMapper.updateById(version);

            // 旧当前版本归档
            archivePreviousVersion(knowledgeBaseId, versionId);

            kb.setCurrentVersionId(versionId);
            kb.setChunkCount(version.getChunkCount());
            kb.setStatus("ready");
            kb.setErrorMsg(null);
            knowledgeBaseMapper.updateById(kb);
            publishKnowledgeBaseChanged(knowledgeBaseId);

            log.info("文档处理完成: id={}, versionId={}, kept={}, new={}, removed={}",
                    knowledgeBaseId, versionId, diff.keptChunks().size(),
                    diff.newChunks().size(), diff.removedChunks().size());
            metricsService.record(MetricsService.DOCUMENT_PROCESS_DURATION,
                    System.currentTimeMillis() - start, "status", "success");

        } catch (Exception e) {
            log.error("文档处理失败: id={}, versionId={}", knowledgeBaseId, versionId, e);
            // 失败时清理当前版本已写入的切片，避免脏数据
            kbChunkMapper.delete(new LambdaQueryWrapper<KbChunk>()
                    .eq(KbChunk::getKbId, knowledgeBaseId)
                    .eq(KbChunk::getVersionId, versionId));
            version.setStatus("failed");
            version.setChangeSummary((version.getChangeSummary() == null ? "" : version.getChangeSummary())
                    + " 处理失败: " + e.getMessage());
            versionMapper.updateById(version);
            markFailed(kb, e.getMessage());
            metricsService.record(MetricsService.DOCUMENT_PROCESS_DURATION,
                    System.currentTimeMillis() - start, "status", "failed");
        }
    }

    /**
     * 切换生效版本的向量索引：删除当前已发布版本以外的所有向量切片
     */
    public void switchVersionVectors(Long knowledgeBaseId, Long targetVersionId) {
        try {
            LambdaQueryWrapper<KbChunk> wrapper = new LambdaQueryWrapper<KbChunk>()
                    .eq(KbChunk::getKbId, knowledgeBaseId)
                    .ne(KbChunk::getVersionId, targetVersionId)
                    .isNotNull(KbChunk::getVectorId);
            List<KbChunk> toDelete = kbChunkMapper.selectList(wrapper);
            List<String> vectorIds = toDelete.stream()
                    .map(KbChunk::getVectorId)
                    .filter(StringUtils::isNotBlank)
                    .distinct()
                    .collect(Collectors.toList());
            if (!vectorIds.isEmpty()) {
                milvusService.deleteByVectorIds(vectorIds);
            }
            kbChunkMapper.delete(wrapper);
            publishKnowledgeBaseChanged(knowledgeBaseId);
            log.info("版本回滚向量切换完成: kbId={}, targetVersionId={}, removedChunks={}",
                    knowledgeBaseId, targetVersionId, toDelete.size());
        } catch (Exception e) {
            log.warn("版本回滚向量切换失败: kbId={}, err={}", knowledgeBaseId, e.getMessage());
        }
    }

    /**
     * 提取文本并执行结构感知切分。
     * PDF 按页切分以保留页码；DOCX/TXT/Markdown 按全文切分。
     */
    private List<TextChunker.TextChunk> extractAndChunk(KnowledgeBase kb, KbDocumentVersion version, InputStream is) throws Exception {
        String fileType = kb.getFileType() == null ? "" : kb.getFileType().toLowerCase();

        if ("pdf".equals(fileType)) {
            List<DocumentExtractor.PageContent> pages = documentExtractor.extractPdf(is);
            if (pages.isEmpty()) {
                throw new RuntimeException("PDF 未提取到有效文本页");
            }
            List<TextChunker.TextChunk> allChunks = new ArrayList<>();
            int globalIndex = 0;
            for (DocumentExtractor.PageContent page : pages) {
                if (StringUtils.isBlank(page.text())) {
                    continue;
                }
                List<TextChunker.TextChunk> pageChunks = textChunker.chunk(
                        page.text(), kb.getId(), kb.getCategory());
                for (TextChunker.TextChunk chunk : pageChunks) {
                    chunk.setPageNumber(page.pageNumber());
                    chunk.setChunkIndex(globalIndex++);
                    allChunks.add(chunk);
                }
            }
            return allChunks;
        }

        String text = documentExtractor.extract(is, fileType);
        if (StringUtils.isBlank(text)) {
            throw new RuntimeException("文档内容为空，请检查文件");
        }
        return textChunker.chunk(text, kb.getId(), kb.getCategory());
    }

    /**
     * 计算增量差异：相同 content hash 的切片视为未变更，其余按新增/删除处理。
     */
    private IncrementalDiff computeIncrementalDiff(Long knowledgeBaseId, Long versionId, List<TextChunker.TextChunk> newChunks) {
        // 获取当前已发布版本的切片（若当前版本是首个版本，则旧切片为空）
        List<KbChunk> existingChunks = kbChunkMapper.selectList(
                new LambdaQueryWrapper<KbChunk>()
                        .eq(KbChunk::getKbId, knowledgeBaseId)
                        .ne(versionId != null, KbChunk::getVersionId, versionId));

        Map<String, KbChunk> existingByHash = existingChunks.stream()
                .collect(Collectors.toMap(this::chunkHash, c -> c, (a, b) -> a));

        List<TextChunker.TextChunk> kept = new ArrayList<>();
        List<TextChunker.TextChunk> toAdd = new ArrayList<>();
        List<KbChunk> toRemove = new ArrayList<>();
        Set<String> newHashes = new HashSet<>();

        for (TextChunker.TextChunk chunk : newChunks) {
            String hash = chunkHash(chunk);
            if (newHashes.add(hash) && existingByHash.containsKey(hash)) {
                kept.add(chunk);
            } else {
                toAdd.add(chunk);
            }
        }

        Set<String> keptHashes = kept.stream().map(this::chunkHash).collect(Collectors.toSet());
        for (KbChunk old : existingChunks) {
            if (!keptHashes.contains(chunkHash(old))) {
                toRemove.add(old);
            }
        }

        return new IncrementalDiff(kept, toAdd, toRemove);
    }

    private String chunkHash(TextChunker.TextChunk chunk) {
        String normalized = chunk.getContent() == null ? "" : chunk.getContent().replaceAll("\\s+", "").trim();
        return org.springframework.util.DigestUtils.md5DigestAsHex(normalized.getBytes());
    }

    private String chunkHash(KbChunk chunk) {
        String normalized = chunk.getContent() == null ? "" : chunk.getContent().replaceAll("\\s+", "").trim();
        return org.springframework.util.DigestUtils.md5DigestAsHex(normalized.getBytes());
    }

    private void persistNewChunks(List<TextChunker.TextChunk> chunks, Long versionId) {
        for (TextChunker.TextChunk chunk : chunks) {
            KbChunk entity = new KbChunk();
            entity.setKbId(chunk.getKnowledgeBaseId());
            entity.setVersionId(versionId);
            entity.setContent(chunk.getContent());
            entity.setChunkIndex(chunk.getChunkIndex());
            entity.setMetadata(JSON.toJSONString(Map.of(
                    "contentType", chunk.getContentType() != null ? chunk.getContentType() : "",
                    "pageNumber", chunk.getPageNumber(),
                    "chapter", chunk.getChapter() != null ? chunk.getChapter() : ""
            )));
            entity.setVectorId(null);
            kbChunkMapper.insert(entity);
            // 回填实体 ID 供后续 vector_id 回填使用
            chunk.setId(entity.getId());
        }
        log.info("新增 kb_chunk 写入成功: {}条", chunks.size());
    }

    private void backfillVectorIds(List<KbChunk> entities, List<String> vectorIds) {
        for (int i = 0; i < entities.size() && i < vectorIds.size(); i++) {
            KbChunk entity = entities.get(i);
            entity.setVectorId(vectorIds.get(i));
            kbChunkMapper.updateById(entity);
        }
    }

    /**
     * 分批向量化，避免单次请求超限
     */
    private List<List<Float>> batchEmbed(List<TextChunker.TextChunk> chunks) {
        List<List<Float>> allEmbeddings = new ArrayList<>(chunks.size());

        for (int i = 0; i < chunks.size(); i += EMBED_BATCH_SIZE) {
            int end = Math.min(i + EMBED_BATCH_SIZE, chunks.size());
            List<TextChunker.TextChunk> batch = chunks.subList(i, end);

            for (TextChunker.TextChunk chunk : batch) {
                float[] raw = embeddingModel.embed(chunk.getContent());
                List<Float> floats = new ArrayList<>(raw.length);
                for (float f : raw) floats.add(f);
                allEmbeddings.add(floats);
            }

            log.debug("向量化进度: {}/{}", end, chunks.size());
        }

        return allEmbeddings;
    }

    private InputStream openFileStream(String fileUrl) {
        if (StringUtils.isBlank(fileUrl)) return null;
        try {
            // 优先本地路径
            Path localPath = Paths.get(uploadPath, fileUrl);
            if (Files.exists(localPath)) {
                return Files.newInputStream(localPath);
            }
            // 回退 MinIO
            return minioService.getFileStream(fileUrl);
        } catch (Exception e) {
            log.warn("读取文件失败: {}, err={}", fileUrl, e.getMessage());
            return null;
        }
    }

    private void archivePreviousVersion(Long knowledgeBaseId, Long currentVersionId) {
        List<KbDocumentVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<KbDocumentVersion>()
                        .eq(KbDocumentVersion::getKbId, knowledgeBaseId)
                        .eq(KbDocumentVersion::getStatus, "published")
                        .ne(currentVersionId != null, KbDocumentVersion::getId, currentVersionId));
        for (KbDocumentVersion v : versions) {
            v.setStatus("archived");
            v.setExpireTime(java.time.LocalDateTime.now());
            versionMapper.updateById(v);
        }
    }

    private void markFailed(KnowledgeBase kb, String errorMsg) {
        kb.setStatus("failed");
        kb.setErrorMsg(errorMsg);
        knowledgeBaseMapper.updateById(kb);
    }

    private record IncrementalDiff(List<TextChunker.TextChunk> keptChunks,
                                   List<TextChunker.TextChunk> newChunks,
                                   List<KbChunk> removedChunks) {

        public List<Long> removedChunkIds() {
            return removedChunks.stream().map(KbChunk::getId).filter(Objects::nonNull).collect(Collectors.toList());
        }

        public List<String> removedVectorIds() {
            return removedChunks.stream()
                    .map(KbChunk::getVectorId)
                    .filter(StringUtils::isNotBlank)
                    .distinct()
                    .collect(Collectors.toList());
        }

        public List<KbChunk> newChunkEntities() {
            return newChunks.stream()
                    .map(c -> {
                        KbChunk e = new KbChunk();
                        e.setId(c.getId());
                        return e;
                    })
                    .collect(Collectors.toList());
        }
    }
}

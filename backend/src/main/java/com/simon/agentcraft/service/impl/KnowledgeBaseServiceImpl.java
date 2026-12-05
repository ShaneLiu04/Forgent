package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.service.rag.KnowledgeBaseChangedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.KbChunk;
import com.simon.agentcraft.entity.KbDocumentVersion;
import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.mapper.KbChunkMapper;
import com.simon.agentcraft.mapper.KbDocumentVersionMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.service.KnowledgeBaseService;
import com.simon.agentcraft.service.knowledge.DocumentExtractor;
import com.simon.agentcraft.service.knowledge.MilvusService;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.service.knowledge.TextChunker;
import com.simon.agentcraft.mq.MessageProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.DigestInputStream;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 知识库服务实现
 * <p>
 * 支持文档上传、版本管理、增量更新与回滚。
 * 文件优先存储到 MinIO；当 MinIO 不可用时回退到本地磁盘，保持开发环境兼容。
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KbChunkMapper kbChunkMapper;
    private final KbDocumentVersionMapper versionMapper;
    private final MilvusService milvusService;
    private final MinioService minioService;
    private final DocumentExtractor documentExtractor;
    private final TextChunker textChunker;
    private final DocumentProcessTask documentProcessTask;
    private final MessageProducer messageProducer;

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

    /** 单个文件最大 100MB */
    private static final long MAX_FILE_SIZE = 100L * 1024 * 1024;

    /** 允许上传的扩展名集合 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "txt", "md", "markdown");

    /** 允许上传的 MIME 类型集合（作为扩展名校验的二次确认） */
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain",
            "text/markdown",
            "application/octet-stream" // 部分 TXT/Markdown 上传时可能被识别为此类型
    );

    @Override
    @Transactional
    public Long uploadDocument(MultipartFile file, String name, String category, String description, Long userId) {
        validateUploadFile(file, userId);
        String finalName = StringUtils.isNotBlank(name) ? name : file.getOriginalFilename();
        if (StringUtils.isBlank(finalName)) {
            finalName = "未命名文档";
        }
        validateMetadata(finalName, category, description, null);

        // 1. 计算文件哈希并上传文件到对象存储
        String fileHash = computeFileHash(file);
        String fileUrl = uploadToStorage(file);

        // 2. 创建知识库主记录
        KnowledgeBase kb = new KnowledgeBase();
        kb.setName(finalName);
        kb.setDescription(description);
        kb.setCategory(category);
        kb.setFileUrl(fileUrl);
        kb.setFileType(getFileExtension(file.getOriginalFilename()));
        kb.setFileSize(file.getSize());
        kb.setFileHash(fileHash);
        kb.setLatestVersionNo(1);
        kb.setStatus("uploading");
        kb.setChunkCount(0);
        kb.setUserId(userId);
        knowledgeBaseMapper.insert(kb);

        // 3. 创建初始版本记录
        KbDocumentVersion version = new KbDocumentVersion();
        version.setKbId(kb.getId());
        version.setVersionNo(1);
        version.setVersionLabel("v1.0");
        version.setFileUrl(fileUrl);
        version.setFileSize(file.getSize());
        version.setFileHash(fileHash);
        version.setStatus("draft");
        version.setChangeSummary("初始版本");
        version.setCreatedBy(userId);
        versionMapper.insert(version);

        // 4. 关联当前版本
        kb.setCurrentVersionId(version.getId());
        knowledgeBaseMapper.updateById(kb);

        // 5. 事务提交后通过 MQ 发送文档解析任务（Worker 进程负责实际解析）
        final Long kbId = kb.getId();
        final Long versionId = version.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                messageProducer.sendDocumentParseTask(kbId, fileUrl, userId, versionId);
            }
        });

        log.info("文档上传成功: id={}, name={}, userId={}, versionId={}", kb.getId(), finalName, userId, versionId);
        return kb.getId();
    }

    @Override
    @Transactional
    public Long uploadNewVersion(Long kbId, MultipartFile file, String versionLabel, String changeSummary, Long userId) {
        validateUploadFile(file, userId);
        validateMetadata(null, null, null, versionLabel);
        if (changeSummary != null && changeSummary.length() > 1000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "变更摘要不能超过 1000 个字符");
        }
        KnowledgeBase kb = getById(kbId);

        String fileHash = computeFileHash(file);
        // 若文件内容未变化，则无需创建新版本
        if (fileHash.equals(kb.getFileHash())) {
            throw new BusinessException("上传文件与当前版本内容一致，无需更新");
        }

        String fileUrl = uploadToStorage(file);
        int nextVersionNo = (kb.getLatestVersionNo() == null ? 1 : kb.getLatestVersionNo()) + 1;

        KbDocumentVersion version = new KbDocumentVersion();
        version.setKbId(kbId);
        version.setVersionNo(nextVersionNo);
        version.setVersionLabel(StringUtils.isNotBlank(versionLabel) ? versionLabel : "v" + nextVersionNo);
        version.setFileUrl(fileUrl);
        version.setFileSize(file.getSize());
        version.setFileHash(fileHash);
        version.setStatus("draft");
        version.setChangeSummary(changeSummary);
        version.setCreatedBy(userId);
        versionMapper.insert(version);

        kb.setLatestVersionNo(nextVersionNo);
        kb.setStatus("uploading");
        knowledgeBaseMapper.updateById(kb);

        // 事务提交后通过 MQ 发送文档解析任务
        final Long versionId = version.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                messageProducer.sendDocumentParseTask(kbId, fileUrl, userId, versionId);
            }
        });

        log.info("知识库新版本上传成功: kbId={}, versionId={}, versionNo={}", kbId, versionId, nextVersionNo);
        return versionId;
    }

    @Override
    @Transactional
    public void rollbackVersion(Long kbId, Long versionId) {
        KnowledgeBase kb = getById(kbId);
        KbDocumentVersion target = versionMapper.selectById(versionId);
        if (target == null || !target.getKbId().equals(kbId)) {
            throw new BusinessException("版本不存在");
        }
        if (!"published".equals(target.getStatus())) {
            throw new BusinessException("只能回滚到已发布版本");
        }

        // 将当前版本设为过期，目标版本设为当前生效
        KbDocumentVersion current = versionMapper.selectById(kb.getCurrentVersionId());
        if (current != null) {
            current.setExpireTime(java.time.LocalDateTime.now());
            versionMapper.updateById(current);
        }

        kb.setCurrentVersionId(versionId);
        kb.setFileUrl(target.getFileUrl());
        kb.setFileHash(target.getFileHash());
        kb.setFileSize(target.getFileSize());
        knowledgeBaseMapper.updateById(kb);

        // 异步切换向量索引：保留目标版本向量，删除当前版本向量
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                documentProcessTask.switchVersionVectors(kbId, versionId);
            }
        });

        log.info("知识库回滚成功: kbId={}, versionId={}", kbId, versionId);
    }

    @Override
    @Transactional
    public void publishVersion(Long kbId, Long versionId) {
        KnowledgeBase kb = getById(kbId);
        KbDocumentVersion version = versionMapper.selectById(versionId);
        if (version == null || !version.getKbId().equals(kbId)) {
            throw new BusinessException("版本不存在");
        }
        if (!"draft".equals(version.getStatus()) && !"archived".equals(version.getStatus())) {
            throw new BusinessException("只有草稿或已归档版本可以重新发布");
        }

        // 旧当前版本过期
        KbDocumentVersion current = versionMapper.selectById(kb.getCurrentVersionId());
        if (current != null) {
            current.setStatus("archived");
            current.setExpireTime(java.time.LocalDateTime.now());
            versionMapper.updateById(current);
        }

        version.setStatus("published");
        version.setEffectiveTime(java.time.LocalDateTime.now());
        versionMapper.updateById(version);

        kb.setCurrentVersionId(versionId);
        kb.setFileUrl(version.getFileUrl());
        kb.setFileHash(version.getFileHash());
        kb.setFileSize(version.getFileSize());
        kb.setChunkCount(version.getChunkCount());
        kb.setStatus("ready");
        knowledgeBaseMapper.updateById(kb);

        log.info("知识库版本发布成功: kbId={}, versionId={}", kbId, versionId);
    }

    @Override
    public Page<KnowledgeBase> listKnowledge(Integer current, Integer size, String category, String status) {
        Page<KnowledgeBase> page = new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 100));
        LambdaQueryWrapper<KnowledgeBase> wrapper = new LambdaQueryWrapper<KnowledgeBase>()
                .eq(KnowledgeBase::getDeleted, 0)
                .eq(StringUtils.isNotBlank(category), KnowledgeBase::getCategory, category)
                .eq(StringUtils.isNotBlank(status), KnowledgeBase::getStatus, status)
                .orderByDesc(KnowledgeBase::getCreateTime);
        return knowledgeBaseMapper.selectPage(page, wrapper);
    }

    @Override
    public KnowledgeBase getById(Long id) {
        KnowledgeBase kb = knowledgeBaseMapper.selectById(id);
        if (kb == null || kb.getDeleted() == 1) {
            throw new BusinessException(ResultCode.KNOWLEDGE_NOT_FOUND);
        }
        return kb;
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        KnowledgeBase kb = getById(id);
        final String fileUrl = kb.getFileUrl();
        // 1. 先删除关系型数据（事务内），保证业务状态一致
        kbChunkMapper.delete(new LambdaQueryWrapper<KbChunk>().eq(KbChunk::getKbId, id));
        versionMapper.delete(new LambdaQueryWrapper<KbDocumentVersion>().eq(KbDocumentVersion::getKbId, id));
        knowledgeBaseMapper.deleteById(id);
        publishKnowledgeBaseChanged(id);

        // 2. 事务提交后再清理向量与文件，避免 DB 回滚造成向量/文件已删而记录仍在
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    milvusService.deleteByKnowledgeBaseId(id);
                } catch (Exception e) {
                    log.warn("[KnowledgeBase] 删除 Milvus 向量失败, 将产生向量孤儿, id={}, err={}", id, e.getMessage());
                }
                deleteStorageFile(fileUrl);
            }
        });
        log.info("知识库删除事务已提交, 异步清理向量与文件: id={}", id);
    }

    @Override
    public List<String> listCategories() {
        return knowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KnowledgeBase>()
                        .eq(KnowledgeBase::getDeleted, 0)
                        .select(KnowledgeBase::getCategory)
                        .groupBy(KnowledgeBase::getCategory)
        ).stream().map(KnowledgeBase::getCategory).distinct().collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void reprocess(Long id) {
        KnowledgeBase kb = getById(id);
        if (!"failed".equals(kb.getStatus())) {
            throw new BusinessException("只有处理失败的文档才能重新处理");
        }
        Long versionId = kb.getCurrentVersionId();
        if (versionId == null) {
            throw new BusinessException("当前知识库没有关联版本");
        }
        kb.setStatus("uploading");
        knowledgeBaseMapper.updateById(kb);
        // 通过 MQ 发送文档解析任务（Worker 进程负责实际解析）
        messageProducer.sendDocumentParseTask(id, kb.getFileUrl(), kb.getUserId(), versionId);
    }

    // ==================== 私有方法 ====================

    private void validateMetadata(String name, String category, String description, String versionLabel) {
        if (name != null && name.length() > 200) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "知识库名称不能超过 200 个字符");
        }
        if (category != null && category.length() > 50) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "知识库分类不能超过 50 个字符");
        }
        if (description != null && description.length() > 1000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "知识库描述不能超过 1000 个字符");
        }
        if (versionLabel != null && versionLabel.length() > 100) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "版本标签不能超过 100 个字符");
        }
    }

    private void validateUploadFile(MultipartFile file, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("单个文件大小不能超过 100MB");
        }
        String originalName = file.getOriginalFilename();
        String fileType = getFileExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(fileType.toLowerCase(Locale.ROOT))) {
            throw new BusinessException("不支持的文件格式，请上传 PDF/Word(docx)/TXT/Markdown 文件");
        }
        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            log.warn("[KnowledgeBase] 上传文件 MIME 类型不匹配: name={} contentType={}", originalName, contentType);
            throw new BusinessException("文件内容类型校验失败，请上传合法文档");
        }
        if (userId == null) {
            throw new BusinessException("上传用户不能为空");
        }
    }

    private String uploadToStorage(MultipartFile file) {
        try {
            return minioService.uploadFile(file, "knowledge");
        } catch (Exception e) {
            log.warn("MinIO 上传失败，回退到本地磁盘: {}", e.getMessage());
            return saveToLocal(file);
        }
    }

    /**
     * 保存文件到本地磁盘，返回相对路径（作为 fileUrl 存入数据库）
     */
    private String saveToLocal(MultipartFile file) {
        try {
            String originalName = file.getOriginalFilename();
            String ext = getFileExtension(originalName);
            String filename = UUID.randomUUID() + "." + ext;
            Path dir = Paths.get("uploads", "knowledge");
            Files.createDirectories(dir);
            Path dest = dir.resolve(filename);
            file.transferTo(dest.toAbsolutePath().toFile());
            String relativePath = "knowledge/" + filename;
            log.info("文档已保存到本地: {}", dest.toAbsolutePath());
            return relativePath;
        } catch (IOException e) {
            throw new BusinessException("文件保存失败: " + e.getMessage());
        }
    }

    private void deleteStorageFile(String fileUrl) {
        if (StringUtils.isBlank(fileUrl)) return;
        try {
            minioService.deleteFile(fileUrl);
        } catch (Exception e) {
            log.warn("MinIO 文件删除失败，尝试本地删除: {}", e.getMessage());
            try {
                Path path = Paths.get("uploads", fileUrl);
                Files.deleteIfExists(path);
            } catch (IOException ie) {
                log.warn("本地文件删除失败: {}", ie.getMessage());
            }
        }
    }

    private String computeFileHash(MultipartFile file) {
        try (InputStream is = file.getInputStream();
             DigestInputStream dis = new DigestInputStream(is, MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[8192];
            while (dis.read(buffer) != -1) {
                // 读取过程自动更新摘要
            }
            byte[] digest = dis.getMessageDigest().digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("文件哈希计算失败，使用随机值: {}", e.getMessage());
            return UUID.randomUUID().toString();
        }
    }

    private String getFileExtension(String filename) {
        if (filename == null || !filename.contains(".")) return "txt";
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}

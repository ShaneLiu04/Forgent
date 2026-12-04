package com.simon.agentcraft.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.entity.KnowledgeBase;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库服务接口
 */
public interface KnowledgeBaseService {

    /**
     * 上传并解析文档（异步）
     * @return 知识库记录ID
     */
    Long uploadDocument(MultipartFile file, String name, String category, String description, Long userId);

    /**
     * 分页查询知识库列表
     */
    Page<KnowledgeBase> listKnowledge(Integer current, Integer size, String category, String status);

    /**
     * 获取知识库详情
     */
    KnowledgeBase getById(Long id);

    /**
     * 删除知识库（同步删除 Milvus 向量）
     */
    void deleteById(Long id);

    /**
     * 获取所有分类
     */
    java.util.List<String> listCategories();

    /**
     * 重新处理文档（处理失败时重试）
     */
    void reprocess(Long id);

    /**
     * 上传新版本文档并触发增量解析
     * @return 新版本记录ID
     */
    Long uploadNewVersion(Long kbId, MultipartFile file, String versionLabel, String changeSummary, Long userId);

    /**
     * 回滚到指定版本
     */
    void rollbackVersion(Long kbId, Long versionId);

    /**
     * 发布指定版本（草稿变为已发布）
     */
    void publishVersion(Long kbId, Long versionId);
}

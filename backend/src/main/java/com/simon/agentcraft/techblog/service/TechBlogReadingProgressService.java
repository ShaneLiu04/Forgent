package com.simon.agentcraft.techblog.service;

import com.simon.agentcraft.techblog.entity.TechBlogReadingProgress;

/**
 * 阅读进度服务
 */
public interface TechBlogReadingProgressService {

    /**
     * 保存或更新阅读进度
     */
    void saveOrUpdate(Long userId, Long articleId, Boolean isRead, Integer progressPercent, String lastPosition);

    /**
     * 查询用户某篇文章的阅读进度
     */
    TechBlogReadingProgress getByUserAndArticle(Long userId, Long articleId);
}

package com.simon.agentcraft.techblog.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.dto.ArticleQueryDTO;

import java.util.List;

/**
 * 博客文章服务
 */
public interface TechBlogArticleService extends IService<TechBlogArticle> {

    /**
     * 根据原始 URL 查询
     */
    TechBlogArticle getByOriginalUrl(String url);

    /**
     * 根据任务 ID 查询文章列表
     */
    List<TechBlogArticle> listByCrawlTaskId(String taskId);

    /**
     * 分页查询文章（带过滤条件）
     */
    IPage<TechBlogArticle> pageArticles(IPage<TechBlogArticle> page, ArticleQueryDTO query);

    /**
     * 更新文章状态
     */
    boolean updateStatus(Long articleId, String status, String failReason);
}

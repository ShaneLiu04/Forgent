package com.simon.agentcraft.techblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 博客文章 Mapper
 */
@Mapper
public interface TechBlogArticleMapper extends BaseMapper<TechBlogArticle> {

    /**
     * 根据原始 URL 查询文章
     */
    @Select("SELECT * FROM tech_blog_article WHERE original_url = #{url} AND deleted = 0 LIMIT 1")
    TechBlogArticle selectByOriginalUrl(@Param("url") String url);

    /**
     * 根据任务 ID 查询文章列表
     */
    @Select("SELECT * FROM tech_blog_article WHERE crawl_task_id = #{taskId} AND deleted = 0")
    List<TechBlogArticle> selectByCrawlTaskId(@Param("taskId") String taskId);
}

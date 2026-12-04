package com.simon.agentcraft.techblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.techblog.entity.TechBlogReadingProgress;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 阅读进度 Mapper
 */
@Mapper
public interface TechBlogReadingProgressMapper extends BaseMapper<TechBlogReadingProgress> {

    @Select("SELECT * FROM tech_blog_reading_progress WHERE user_id = #{userId} AND article_id = #{articleId} LIMIT 1")
    TechBlogReadingProgress selectByUserAndArticle(@Param("userId") Long userId, @Param("articleId") Long articleId);
}

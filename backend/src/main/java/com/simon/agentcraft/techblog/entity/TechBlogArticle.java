package com.simon.agentcraft.techblog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * TechBlogHub 博客文章主表
 */
@Data
@TableName("tech_blog_article")
public class TechBlogArticle {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sourceId;

    private String originalUrl;

    private String titleEn;

    private String titleZh;

    private String author;

    private LocalDate publishDate;

    private String contentEn;

    private String contentZh;

    private String summaryZh;

    private Integer readingTimeMinutes;

    private String tags;

    private String status;

    private String vectorId;

    private String crawlTaskId;

    private String failReason;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

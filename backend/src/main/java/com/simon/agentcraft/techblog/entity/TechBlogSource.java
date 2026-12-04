package com.simon.agentcraft.techblog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * TechBlogHub 厂商来源配置
 */
@Data
@TableName("tech_blog_source")
public class TechBlogSource {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String displayName;

    private String domain;

    private String rssUrl;

    private String sitemapUrl;

    private String apiEndpoint;

    private String crawlStrategy;

    private String contentSelector;

    private Integer requestIntervalMs;

    private Integer isActive;

    private LocalDateTime lastCrawledAt;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}

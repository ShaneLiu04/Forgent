package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章详情
 */
@Data
public class ArticleDetailVO {

    private Long id;
    private String source;
    private String sourceDisplayName;
    private String originalUrl;
    private String titleZh;
    private String titleEn;
    private String author;
    private LocalDate publishDate;
    private String contentZh;
    private String contentEn;
    private String summaryZh;
    private Integer readingTimeMinutes;
    private List<String> tags;
    private String status;
    private LocalDateTime createdAt;
    private ReadingProgressVO readingProgress;
}

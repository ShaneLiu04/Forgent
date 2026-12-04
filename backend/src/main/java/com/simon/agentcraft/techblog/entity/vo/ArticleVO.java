package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 文章列表项
 */
@Data
public class ArticleVO {

    private Long id;
    private String source;
    private String sourceDisplayName;
    private String titleZh;
    private String titleEn;
    private String author;
    private LocalDate publishDate;
    private String summaryZh;
    private Integer readingTimeMinutes;
    private List<String> tags;
    private Boolean isRead;
    private String vectorId;
    private String status;
}

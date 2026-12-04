package com.simon.agentcraft.techblog.entity.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 文章列表查询参数
 */
@Data
public class ArticleQueryDTO {

    private Long sourceId;
    private String status;
    private String keyword;
    private LocalDate since;
    private LocalDate until;
    private List<String> tags;
    private String sortField = "publishDate";
    private String sortOrder = "desc";
}

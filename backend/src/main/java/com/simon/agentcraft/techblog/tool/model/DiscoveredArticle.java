package com.simon.agentcraft.techblog.tool.model;

import lombok.Data;

import java.time.LocalDate;

/**
 * 发现的文章元数据
 */
@Data
public class DiscoveredArticle {

    private String title;
    private String url;
    private LocalDate publishDate;
    private String author;
}

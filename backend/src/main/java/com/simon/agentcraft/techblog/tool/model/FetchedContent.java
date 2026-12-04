package com.simon.agentcraft.techblog.tool.model;

import lombok.Data;

/**
 * 抓取到的正文内容
 */
@Data
public class FetchedContent {

    private String title;
    private String author;
    private String publishDate;
    private String markdown;
    private String html;
}

package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

/**
 * 抓取任务信息
 */
@Data
public class CrawlTaskVO {

    private String taskId;
    private String status;
    private Integer estimatedDurationSeconds;
}

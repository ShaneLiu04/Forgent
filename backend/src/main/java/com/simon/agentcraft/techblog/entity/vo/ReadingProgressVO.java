package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 阅读进度视图
 */
@Data
public class ReadingProgressVO {

    private Boolean isRead;
    private Integer progressPercent;
    private String lastPosition;
    private LocalDateTime lastReadAt;
}

package com.simon.agentcraft.techblog.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 阅读进度提交
 */
@Data
public class ReadingProgressDTO {

    private Boolean isRead;

    @Min(0)
    @Max(100)
    private Integer progressPercent;

    private String lastPosition;
}

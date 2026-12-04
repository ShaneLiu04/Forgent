package com.simon.agentcraft.techblog.entity.vo;

import lombok.Data;

/**
 * 导出任务信息
 */
@Data
public class ExportTaskVO {

    private String exportId;
    private String status;
    private Integer estimatedSeconds;
}

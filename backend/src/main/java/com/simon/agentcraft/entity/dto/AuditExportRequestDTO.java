package com.simon.agentcraft.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 审计消息导出请求
 */
@Data
public class AuditExportRequestDTO {

    /** 导出格式: csv|json */
    @Pattern(regexp = "csv|json", message = "导出格式仅支持 csv 或 json")
    private String format;

    /** 过滤条件 */
    @Valid
    private AuditQueryDTO filters;
}

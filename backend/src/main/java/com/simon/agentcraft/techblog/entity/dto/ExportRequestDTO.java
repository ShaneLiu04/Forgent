package com.simon.agentcraft.techblog.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 离线站点导出请求
 */
@Data
public class ExportRequestDTO {

    @NotBlank(message = "站点名称不能为空")
    private String name;

    private List<String> sources;
    private List<String> tags;
    private LocalDate since;
    private LocalDate until;
    private Boolean includeOriginal = false;
    private String format = "static-site";
}

package com.simon.agentcraft.techblog.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 触发抓取任务请求
 */
@Data
public class CrawlRequestDTO {

    private String query;

    @NotEmpty(message = "来源厂商不能为空")
    private List<String> sources;

    @Min(1)
    @Max(50)
    private Integer maxArticles = 10;

    private LocalDate since;
    private LocalDate until;
    private List<String> tags;
    private Boolean autoTranslate = true;
    private Boolean autoExport = false;
}

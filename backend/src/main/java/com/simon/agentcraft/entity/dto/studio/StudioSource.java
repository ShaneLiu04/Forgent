package com.simon.agentcraft.entity.dto.studio;

import lombok.Data;

/**
 * Studio 生成结果引用的知识库片段
 */
@Data
public class StudioSource {
    private Integer index;
    private Long kbId;
    private String sourceName;
    private String chapter;
    private Integer page;
    private Float score;
    private String snippet;
}

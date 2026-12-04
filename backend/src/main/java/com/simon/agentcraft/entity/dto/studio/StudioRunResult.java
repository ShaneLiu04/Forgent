package com.simon.agentcraft.entity.dto.studio;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Skill 运行 / Agent 对话的返回结果
 */
@Data
public class StudioRunResult {
    private String output;
    private List<StudioSource> sources = new ArrayList<>();
    /** 本次实际生效的 Skill 名称 */
    private List<String> skills = new ArrayList<>();
    private Long latencyMs;
}

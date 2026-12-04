package com.simon.agentcraft.model;

import lombok.Data;
import java.util.List;

/**
 * CodeArtifact：代码生成结果实体，封装生成的代码、解释和依赖信息
 */
@Data
public class CodeArtifact {
    /** 生成的代码内容 */
    private String code;
    /** 代码解释说明 */
    private String explanation;
    /** 依赖列表 */
    private List<String> dependencies;
    /** 编程语言 */
    private String language;
    /** 代码文件名 */
    private String fileName;
    /** 代码行数估算 */
    private Integer lineCount;
    /** 复杂度评分 (1-10) */
    private Integer complexityScore;
}

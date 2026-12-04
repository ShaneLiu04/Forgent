package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创作输出中心实体
 * 对应数据表: generated_output
 */
@Data
@TableName("generated_output")
public class GeneratedOutput {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 输出唯一标识 */
    private String outputKey;

    /** 标题 */
    private String title;

    /** 输出类型：flashcard/quiz/mindmap/knowledge_graph/chart/ppt/report/podcast */
    private String outputType;

    /** 来源：chat/craft/kb */
    private String sourceType;

    /** 来源 ID */
    private Long sourceId;

    /** 内容（Markdown / JSON / Mermaid） */
    private String content;

    /** 导出文件 URL（MinIO） */
    private String contentUrl;

    /** 元数据（JSON） */
    private String metadata;

    /** 状态：GENERATING / READY / FAILED */
    private String status;

    /** 创建者用户ID */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

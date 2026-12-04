package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 笔记实体
 * 对应数据表: note
 */
@Data
@TableName("note")
public class Note {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 笔记唯一标识 */
    private String noteKey;

    /** 标题 */
    private String title;

    /** Markdown 内容 */
    private String content;

    /** 摘要 */
    private String summary;

    /** 标签列表（JSON 数组） */
    private String tags;

    /** 引用的知识库片段ID列表（JSON 数组） */
    private String kbReferences;

    /** 引用的输出成果ID列表（JSON 数组） */
    private String outputReferences;

    /** 状态：ACTIVE / ARCHIVED */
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

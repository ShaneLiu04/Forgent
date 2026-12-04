package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

import com.simon.agentcraft.tenant.TenantTable;

/**
 * 历史知识库文档实体
 */
@Data
@TenantTable
@TableName("kb_knowledge_base")
public class KnowledgeBase {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String description;

    private String category;

    private String fileUrl;

    private String fileType;

    private Long fileSize;

    private Integer chunkCount;

    /** 当前生效版本ID */
    private Long currentVersionId;

    /** 最新版本号 */
    private Integer latestVersionNo;

    /** 当前文件哈希（SHA-256） */
    private String fileHash;

    /** 状态: uploading/processing/ready/failed */
    private String status;

    private String errorMsg;

    /** 创建者用户ID */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

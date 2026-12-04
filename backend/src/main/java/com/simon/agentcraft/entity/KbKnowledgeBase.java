package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

import com.simon.agentcraft.tenant.TenantTable;

/**
 * 知识库文档实体
 * 对应数据表: kb_knowledge_base
 */
@Data
@TenantTable
@TableName("kb_knowledge_base")
public class KbKnowledgeBase {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 知识库/文档名称 */
    private String name;

    /** 分类（技术/法律/产品/通用等） */
    private String category;

    private String description;

    /** 原始文件存储路径 (MinIO) */
    private String fileUrl;

    /** 文件类型: pdf/docx/md/txt */
    private String fileType;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 切片数量 */
    private Integer chunkCount;

    /** 当前生效版本ID */
    private Long currentVersionId;

    /** 最新版本号 */
    private Integer latestVersionNo;

    /** 当前文件哈希（SHA-256） */
    private String fileHash;

    /** 状态: uploading/processing/ready/error */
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

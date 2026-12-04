package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档版本实体
 * 对应数据表: kb_document_version
 */
@Data
@TableName("kb_document_version")
public class KbDocumentVersion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属知识库ID */
    private Long kbId;

    /** 版本号（自增） */
    private Integer versionNo;

    /** 版本标签（v1.0 / 草案等） */
    private String versionLabel;

    /** 版本文件存储路径 */
    private String fileUrl;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 文件哈希（SHA-256） */
    private String fileHash;

    /** 切片数量 */
    private Integer chunkCount;

    /** 状态: draft/published/archived */
    private String status;

    /** 变更摘要 */
    private String changeSummary;

    /** 生效时间 */
    private LocalDateTime effectiveTime;

    /** 过期时间 */
    private LocalDateTime expireTime;

    /** 创建者用户ID */
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}

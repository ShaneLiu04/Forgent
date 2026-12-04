package com.simon.agentcraft.openapi;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * API Key 实体
 * <p>对应数据表 api_key，存储 API Key 的哈希值、租户、权限范围与生命周期。</p>
 */
@Data
@TableName("api_key")
public class ApiKey {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户ID */
    private String tenantId;

    /** 创建者用户ID */
    private Long userId;

    /** API Key 哈希值（前缀 ac_ 的明文仅展示一次） */
    private String apiKeyHash;

    /** API Key 前缀（用于列表展示，如 ac_abc123...） */
    private String apiKeyPrefix;

    /** Key 名称 */
    private String name;

    /** 权限范围（JSON 数组） */
    private String scopes;

    /** 最后使用时间 */
    private LocalDateTime lastUsedAt;

    /** 过期时间，null 表示永不过期 */
    private LocalDateTime expiresAt;

    /** 状态: ACTIVE / REVOKED / EXPIRED */
    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

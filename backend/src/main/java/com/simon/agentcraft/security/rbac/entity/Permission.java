package com.simon.agentcraft.security.rbac.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限实体
 * 基于资源的细粒度权限控制
 */
@Data
@TableName("sys_permission")
public class Permission {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 权限编码（唯一标识） */
    private String permissionCode;

    /** 权限名称 */
    private String permissionName;

    /** 资源类型：KNOWLEDGE_BASE, TOOL, PROMPT_TEMPLATE, EXPERIMENT, USER, SYSTEM */
    private String resourceType;

    /** 资源ID（可为空，表示通配） */
    private String resourceId;

    /** 操作类型：READ, WRITE, DELETE, EXECUTE, ADMIN */
    private String action;

    /** 父权限ID（支持权限树） */
    private Long parentId;

    /** 排序号 */
    private Integer sortOrder;

    /** 状态：0-禁用 1-启用 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

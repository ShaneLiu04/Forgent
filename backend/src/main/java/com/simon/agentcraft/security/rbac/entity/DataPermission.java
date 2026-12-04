package com.simon.agentcraft.security.rbac.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据权限实体（行级/字段级）
 * 用于知识库、实验等资源的数据隔离
 */
@Data
@TableName("sys_data_permission")
public class DataPermission {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户ID（与roleId二选一） */
    private Long userId;

    /** 角色ID（与用户ID二选一） */
    private Long roleId;

    /** 资源类型：KNOWLEDGE_BASE, TOOL, PROMPT_TEMPLATE, EXPERIMENT, USER, SYSTEM */
    private String resourceType;

    /** 资源ID（可为空，表示通配） */
    private String resourceId;

    /**
     * 数据权限范围：
     * ALL - 全部数据
     * OWN - 仅本人数据
     * DEPT - 部门数据
     * TEAM - 团队数据
     * CUSTOM - 自定义
     */
    private String scope;

    /** 自定义范围规则（如 dept_id in (1,2,3)） */
    private String customRule;

    /** 状态：0-禁用 1-启用 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}

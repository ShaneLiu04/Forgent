package com.simon.agentcraft.security.rbac.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 角色-权限关联表
 */
@Data
@TableName("sys_role_permission")
public class RolePermission {

    private Long roleId;

    private Long permissionId;

    private LocalDateTime createTime;
}

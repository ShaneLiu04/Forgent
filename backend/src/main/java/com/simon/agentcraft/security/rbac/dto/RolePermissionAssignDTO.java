package com.simon.agentcraft.security.rbac.dto;

import lombok.Data;

import java.util.List;

/**
 * 角色权限分配 DTO
 */
@Data
public class RolePermissionAssignDTO {

    private List<Long> permissionIds;
}

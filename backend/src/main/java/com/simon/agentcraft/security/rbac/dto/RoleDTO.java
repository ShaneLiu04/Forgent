package com.simon.agentcraft.security.rbac.dto;

import lombok.Data;

import java.util.List;

/**
 * 角色 DTO
 */
@Data
public class RoleDTO {

    private Long id;
    private String roleCode;
    private String roleName;
    private String description;
    private Long parentRoleId;
    private Integer status;
    private List<Long> permissionIds;
}

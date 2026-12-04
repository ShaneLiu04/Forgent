package com.simon.agentcraft.security.rbac.dto;

import lombok.Data;

import java.util.List;

/**
 * 权限 DTO
 */
@Data
public class PermissionDTO {

    private Long id;
    private String permissionCode;
    private String permissionName;
    private String resourceType;
    private String resourceId;
    private String action;
    private Long parentId;
    private Integer sortOrder;
    private Integer status;
    private List<PermissionDTO> children;
}

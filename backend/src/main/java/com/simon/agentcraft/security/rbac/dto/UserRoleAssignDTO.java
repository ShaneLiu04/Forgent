package com.simon.agentcraft.security.rbac.dto;

import lombok.Data;

import java.util.List;

/**
 * 用户角色分配 DTO
 */
@Data
public class UserRoleAssignDTO {

    private List<Long> roleIds;
}

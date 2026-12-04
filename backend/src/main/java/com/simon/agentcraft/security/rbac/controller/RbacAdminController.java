package com.simon.agentcraft.security.rbac.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.security.rbac.dto.PermissionDTO;
import com.simon.agentcraft.security.rbac.dto.RoleDTO;
import com.simon.agentcraft.security.rbac.dto.RolePermissionAssignDTO;
import com.simon.agentcraft.security.rbac.dto.UserRoleAssignDTO;
import com.simon.agentcraft.security.rbac.entity.Permission;
import com.simon.agentcraft.security.rbac.entity.Role;
import com.simon.agentcraft.security.rbac.service.PermissionService;
import com.simon.agentcraft.security.rbac.service.RbacService;
import com.simon.agentcraft.security.rbac.service.RoleService;
import com.simon.agentcraft.security.rbac.service.UserRoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * RBAC 管理员接口
 * 提供角色、权限、用户角色分配的管理功能
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/admin/rbac")
@RequiredArgsConstructor
public class RbacAdminController {

    private final RoleService roleService;
    private final PermissionService permissionService;
    private final RbacService rbacService;
    private final UserRoleService userRoleService;

    // ==================== 角色管理 ====================

    /**
     * 获取角色列表
     */
    @GetMapping("/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Role>> listRoles() {
        return Result.success(roleService.listRoles());
    }

    /**
     * 创建角色
     */
    @PostMapping("/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Role> createRole(@RequestBody RoleDTO roleDTO) {
        Role role = roleService.createRole(roleDTO);
        return Result.success(role);
    }

    /**
     * 更新角色
     */
    @PutMapping("/roles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Role> updateRole(@PathVariable Long id, @RequestBody RoleDTO roleDTO) {
        Role role = roleService.updateRole(id, roleDTO);
        return Result.success(role);
    }

    /**
     * 删除角色
     */
    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteRole(@PathVariable Long id) {
        roleService.deleteRole(id);
        return Result.success();
    }

    /**
     * 获取角色详情
     */
    @GetMapping("/roles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Role> getRole(@PathVariable Long id) {
        return Result.success(roleService.getRoleById(id));
    }

    // ==================== 权限管理 ====================

    /**
     * 获取权限树形列表
     */
    @GetMapping("/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<?>> listPermissions(@RequestParam(required = false) String resourceType) {
        return Result.success(permissionService.listPermissionTree(resourceType));
    }

    /**
     * 创建权限
     */
    @PostMapping("/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Permission> createPermission(@RequestBody PermissionDTO permissionDTO) {
        Permission permission = permissionService.createPermission(permissionDTO);
        return Result.success(permission);
    }

    /**
     * 更新权限
     */
    @PutMapping("/permissions/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Permission> updatePermission(@PathVariable Long id, @RequestBody PermissionDTO permissionDTO) {
        Permission permission = permissionService.updatePermission(id, permissionDTO);
        return Result.success(permission);
    }

    /**
     * 删除权限
     */
    @DeleteMapping("/permissions/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deletePermission(@PathVariable Long id) {
        permissionService.deletePermission(id);
        return Result.success();
    }

    // ==================== 角色权限分配 ====================

    /**
     * 为角色分配权限
     */
    @PostMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> assignPermissionsToRole(@PathVariable Long roleId,
                                                   @RequestBody RolePermissionAssignDTO dto) {
        roleService.assignPermissions(roleId, dto.getPermissionIds());
        return Result.success();
    }

    /**
     * 获取角色的权限列表
     */
    @GetMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Permission>> getRolePermissions(@PathVariable Long roleId) {
        return Result.success(permissionService.listByResourceType(null));
    }

    // ==================== 用户角色管理 ====================

    /**
     * 查看用户角色
     */
    @GetMapping("/users/{userId}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Role>> getUserRoles(@PathVariable Long userId) {
        return Result.success(userRoleService.getUserRoles(userId));
    }

    /**
     * 分配用户角色
     */
    @PostMapping("/users/{userId}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> assignRolesToUser(@PathVariable Long userId,
                                           @RequestBody UserRoleAssignDTO dto) {
        // 从当前登录用户获取管理员ID（简化实现）
        userRoleService.assignRolesToUser(userId, dto.getRoleIds(), 0L);
        return Result.success();
    }

    /**
     * 查看用户权限
     */
    @GetMapping("/users/{userId}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Permission>> getUserPermissions(@PathVariable Long userId) {
        return Result.success(rbacService.getUserPermissions(userId));
    }
}

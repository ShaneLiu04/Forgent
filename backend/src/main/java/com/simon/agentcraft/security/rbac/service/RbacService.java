package com.simon.agentcraft.security.rbac.service;

import com.simon.agentcraft.security.rbac.entity.DataPermission;
import com.simon.agentcraft.security.rbac.entity.Permission;
import com.simon.agentcraft.security.rbac.entity.Role;
import com.simon.agentcraft.security.rbac.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * RBAC 核心权限校验服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RbacService {

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final UserRoleMapper userRoleMapper;
    private final DataPermissionMapper dataPermissionMapper;

    /**
     * 判断用户是否拥有某资源的某操作权限
     */
    public boolean hasPermission(Long userId, String resourceType, String resourceId, String action) {
        if (userId == null) {
            return false;
        }

        // 获取用户所有权限
        List<Permission> permissions = getUserPermissions(userId);
        if (CollectionUtils.isEmpty(permissions)) {
            return false;
        }

        // 通配权限匹配（ADMIN 表示所有权限）
        for (Permission p : permissions) {
            if (matchPermission(p, resourceType, resourceId, action)) {
                return true;
            }
        }

        log.debug("用户[{}] 无权限: resourceType={}, resourceId={}, action={}",
                userId, resourceType, resourceId, action);
        return false;
    }

    /**
     * 判断用户是否拥有某角色
     */
    public boolean hasRole(Long userId, String roleCode) {
        if (userId == null || !org.springframework.util.StringUtils.hasText(roleCode)) {
            return false;
        }
        List<String> roleCodes = roleMapper.selectRoleCodesByUserId(userId);
        return roleCodes.contains(roleCode);
    }

    /**
     * 获取用户所有权限（包含角色继承）
     */
    public List<Permission> getUserPermissions(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return permissionMapper.selectPermissionsByUserId(userId);
    }

    /**
     * 获取用户所有权限编码
     */
    public Set<String> getUserPermissionCodes(Long userId) {
        List<Permission> permissions = getUserPermissions(userId);
        return permissions.stream()
                .map(Permission::getPermissionCode)
                .collect(Collectors.toSet());
    }

    /**
     * 获取用户数据权限范围
     */
    public String getUserDataScope(Long userId, String resourceType) {
        if (userId == null) {
            return "NONE";
        }
        List<DataPermission> dataPermissions = dataPermissionMapper.selectByUserIdAndResourceType(userId, resourceType);
        if (CollectionUtils.isEmpty(dataPermissions)) {
            return "OWN"; // 默认仅本人数据
        }

        // 取最宽泛的权限范围
        String scope = "OWN";
        for (DataPermission dp : dataPermissions) {
            if ("ALL".equals(dp.getScope())) {
                return "ALL";
            } else if ("DEPT".equals(dp.getScope()) && !"ALL".equals(scope)) {
                scope = "DEPT";
            } else if ("TEAM".equals(dp.getScope()) && !"ALL".equals(scope) && !"DEPT".equals(scope)) {
                scope = "TEAM";
            }
        }
        return scope;
    }

    /**
     * 获取用户数据权限的自定义规则
     */
    public List<String> getUserDataCustomRules(Long userId, String resourceType) {
        List<DataPermission> dataPermissions = dataPermissionMapper.selectByUserIdAndResourceType(userId, resourceType);
        return dataPermissions.stream()
                .filter(dp -> "CUSTOM".equals(dp.getScope()) && org.springframework.util.StringUtils.hasText(dp.getCustomRule()))
                .map(DataPermission::getCustomRule)
                .collect(Collectors.toList());
    }

    /**
     * 权限匹配逻辑
     */
    private boolean matchPermission(Permission permission, String resourceType, String resourceId, String action) {
        // 资源类型必须匹配（或通配）
        if (!Objects.equals(permission.getResourceType(), resourceType)
                && !"ALL".equals(permission.getResourceType())) {
            return false;
        }

        // 资源ID匹配（resourceId 为空表示通配）
        if (org.springframework.util.StringUtils.hasText(resourceId)
                && org.springframework.util.StringUtils.hasText(permission.getResourceId())
                && !Objects.equals(permission.getResourceId(), resourceId)) {
            return false;
        }

        // 操作类型匹配（ADMIN 通配所有操作）
        if ("ADMIN".equals(permission.getAction())) {
            return true;
        }
        return Objects.equals(permission.getAction(), action);
    }
}

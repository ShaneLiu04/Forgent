package com.simon.agentcraft.security.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.security.rbac.dto.RoleDTO;
import com.simon.agentcraft.security.rbac.entity.Role;
import com.simon.agentcraft.security.rbac.entity.RolePermission;
import com.simon.agentcraft.security.rbac.mapper.RoleMapper;
import com.simon.agentcraft.security.rbac.mapper.RolePermissionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 角色管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;

    /**
     * 创建角色
     */
    @Transactional(rollbackFor = Exception.class)
    public Role createRole(RoleDTO roleDTO) {
        Role role = new Role();
        BeanUtils.copyProperties(roleDTO, role);
        roleMapper.insert(role);

        // 绑定权限
        if (!CollectionUtils.isEmpty(roleDTO.getPermissionIds())) {
            assignPermissions(role.getId(), roleDTO.getPermissionIds());
        }
        log.info("创建角色: roleCode={}", role.getRoleCode());
        return role;
    }

    /**
     * 更新角色
     */
    @Transactional(rollbackFor = Exception.class)
    public Role updateRole(Long id, RoleDTO roleDTO) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw new RuntimeException("角色不存在");
        }
        BeanUtils.copyProperties(roleDTO, role);
        role.setId(id);
        roleMapper.updateById(role);

        // 重新绑定权限
        if (roleDTO.getPermissionIds() != null) {
            rolePermissionMapper.deleteByRoleId(id);
            if (!CollectionUtils.isEmpty(roleDTO.getPermissionIds())) {
                assignPermissions(id, roleDTO.getPermissionIds());
            }
        }
        log.info("更新角色: id={}", id);
        return role;
    }

    /**
     * 删除角色
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(Long id) {
        roleMapper.deleteById(id);
        rolePermissionMapper.deleteByRoleId(id);
        log.info("删除角色: id={}", id);
    }

    /**
     * 获取角色详情
     */
    public Role getRoleById(Long id) {
        return roleMapper.selectById(id);
    }

    /**
     * 角色列表
     */
    public List<Role> listRoles() {
        return roleMapper.selectList(
                new LambdaQueryWrapper<Role>().eq(Role::getStatus, 1)
        );
    }

    /**
     * 为角色分配权限
     */
    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Long roleId, List<Long> permissionIds) {
        if (CollectionUtils.isEmpty(permissionIds)) {
            return;
        }
        rolePermissionMapper.batchInsert(roleId, permissionIds);
        log.info("为角色[{}]分配权限: {}", roleId, permissionIds);
    }

    /**
     * 获取角色的权限ID列表
     */
    public List<Long> getRolePermissionIds(Long roleId) {
        // 使用 roleMapper 或自定义查询获取
        return List.of();
    }

    /**
     * 获取角色的子角色（层级）
     */
    public List<Role> getRoleHierarchy(Long roleId) {
        return roleMapper.selectRoleHierarchy(roleId);
    }
}

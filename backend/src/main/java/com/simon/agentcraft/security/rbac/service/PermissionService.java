package com.simon.agentcraft.security.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.security.rbac.dto.PermissionDTO;
import com.simon.agentcraft.security.rbac.entity.Permission;
import com.simon.agentcraft.security.rbac.mapper.PermissionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 权限管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionService {

    private final PermissionMapper permissionMapper;

    /**
     * 创建权限
     */
    public Permission createPermission(PermissionDTO dto) {
        Permission permission = new Permission();
        BeanUtils.copyProperties(dto, permission);
        permissionMapper.insert(permission);
        log.info("创建权限: permissionCode={}", permission.getPermissionCode());
        return permission;
    }

    /**
     * 更新权限
     */
    public Permission updatePermission(Long id, PermissionDTO dto) {
        Permission permission = permissionMapper.selectById(id);
        if (permission == null) {
            throw new RuntimeException("权限不存在");
        }
        BeanUtils.copyProperties(dto, permission);
        permission.setId(id);
        permissionMapper.updateById(permission);
        log.info("更新权限: id={}", id);
        return permission;
    }

    /**
     * 删除权限
     */
    public void deletePermission(Long id) {
        permissionMapper.deleteById(id);
        log.info("删除权限: id={}", id);
    }

    /**
     * 获取权限详情
     */
    public Permission getPermissionById(Long id) {
        return permissionMapper.selectById(id);
    }

    /**
     * 权限列表（树形结构）
     */
    public List<PermissionDTO> listPermissionTree(String resourceType) {
        List<Permission> permissions;
        if (org.springframework.util.StringUtils.hasText(resourceType)) {
            permissions = permissionMapper.selectByResourceType(resourceType);
        } else {
            permissions = permissionMapper.selectList(
                    new LambdaQueryWrapper<Permission>().eq(Permission::getStatus, 1)
            );
        }
        return buildTree(permissions);
    }

    /**
     * 构建权限树
     */
    private List<PermissionDTO> buildTree(List<Permission> permissions) {
        if (CollectionUtils.isEmpty(permissions)) {
            return Collections.emptyList();
        }

        Map<Long, PermissionDTO> dtoMap = new HashMap<>();
        for (Permission p : permissions) {
            PermissionDTO dto = new PermissionDTO();
            BeanUtils.copyProperties(p, dto);
            dtoMap.put(p.getId(), dto);
        }

        List<PermissionDTO> rootList = new ArrayList<>();
        for (PermissionDTO dto : dtoMap.values()) {
            if (dto.getParentId() == null || dto.getParentId() == 0) {
                rootList.add(dto);
            } else {
                PermissionDTO parent = dtoMap.get(dto.getParentId());
                if (parent != null) {
                    if (parent.getChildren() == null) {
                        parent.setChildren(new ArrayList<>());
                    }
                    parent.getChildren().add(dto);
                }
            }
        }
        return rootList;
    }

    /**
     * 按资源类型查询权限
     */
    public List<Permission> listByResourceType(String resourceType) {
        return permissionMapper.selectByResourceType(resourceType);
    }
}

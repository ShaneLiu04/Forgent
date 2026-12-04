package com.simon.agentcraft.security.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.security.rbac.entity.Role;
import com.simon.agentcraft.security.rbac.entity.UserRole;
import com.simon.agentcraft.security.rbac.mapper.RoleMapper;
import com.simon.agentcraft.security.rbac.mapper.UserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户角色管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserRoleService {

    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;

    /**
     * 获取用户的角色列表
     */
    public List<Role> getUserRoles(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<Long> roleIds = userRoleMapper.selectRoleIdsByUserId(userId);
        if (CollectionUtils.isEmpty(roleIds)) {
            return Collections.emptyList();
        }
        return roleMapper.selectBatchIds(roleIds);
    }

    /**
     * 获取用户的角色ID列表
     */
    public List<Long> getUserRoleIds(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return userRoleMapper.selectRoleIdsByUserId(userId);
    }

    /**
     * 为用户分配角色
     */
    @Transactional(rollbackFor = Exception.class)
    public void assignRolesToUser(Long userId, List<Long> roleIds, Long grantedBy) {
        if (userId == null || CollectionUtils.isEmpty(roleIds)) {
            return;
        }
        // 先删除现有角色关联
        userRoleMapper.deleteByUserId(userId);
        // 批量插入新关联
        userRoleMapper.batchInsert(userId, roleIds, grantedBy);
        log.info("为用户[{}]分配角色: {}", userId, roleIds);
    }

    /**
     * 移除用户的所有角色
     */
    @Transactional(rollbackFor = Exception.class)
    public void removeAllRolesFromUser(Long userId) {
        if (userId == null) {
            return;
        }
        userRoleMapper.deleteByUserId(userId);
        log.info("移除用户[{}]的所有角色", userId);
    }
}

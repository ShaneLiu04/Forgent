package com.simon.agentcraft.tenant;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.simon.agentcraft.security.rbac.entity.Role;
import com.simon.agentcraft.security.rbac.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * 租户 Schema 初始化器
 * 为新租户初始化默认数据：AI 配置、角色权限等
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantSchemaInitializer {

    private final RoleMapper roleMapper;

    /**
     * 初始化新租户数据
     *
     * @param tenantId 租户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void initializeTenant(String tenantId) {
        log.info("[租户初始化] 开始为租户 '{}' 初始化默认数据", tenantId);

        // 1. 初始化默认角色
        initDefaultRoles(tenantId);

        // 2. 初始化默认 AI 配置（如果系统支持租户级配置）
        // 注：当前 AI 配置是全局的，可根据 tenantId 扩展为多租户配置

        log.info("[租户初始化] 租户 '{}' 初始化完成", tenantId);
    }

    /**
     * 初始化默认角色
     */
    private void initDefaultRoles(String tenantId) {
        List<String> defaultRoles = Arrays.asList("admin", "user", "viewer");
        for (String roleCode : defaultRoles) {
            try {
                // 检查角色是否已存在
                Role existingRole = roleMapper.selectOne(
                        new QueryWrapper<Role>().eq("role_code", roleCode).last("LIMIT 1")
                );
                if (existingRole == null) {
                    Role role = new Role();
                    role.setRoleCode(roleCode);
                    role.setRoleName(roleCode.equals("admin") ? "管理员" : roleCode.equals("user") ? "普通用户" : "访客");
                    role.setDescription("系统默认角色");
                    role.setStatus(1);
                    roleMapper.insert(role);
                    log.info("[租户初始化] 创建默认角色: {} for tenant {}", roleCode, tenantId);
                }
            } catch (Exception e) {
                log.warn("[租户初始化] 创建角色 {} 失败: {}", roleCode, e.getMessage());
            }
        }
    }
}

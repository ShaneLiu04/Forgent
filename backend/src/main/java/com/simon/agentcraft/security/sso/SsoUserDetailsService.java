package com.simon.agentcraft.security.sso;

import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.security.rbac.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * SSO 用户加载服务
 * 兼容 LDAP / OAuth2 两种模式的本地用户加载
 */
@Slf4j
@Service("ssoUserDetailsService")
@RequiredArgsConstructor
public class SsoUserDetailsService implements UserDetailsService {

    private final SysUserMapper sysUserMapper;
    private final RoleMapper roleMapper;
    private final SsoProperties ssoProperties;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = sysUserMapper.selectByUsername(username);

        if (user == null) {
            throw new UsernameNotFoundException("SSO 用户不存在: " + username);
        }

        if (user.getStatus() == 0) {
            throw new UsernameNotFoundException("SSO 账号已被禁用");
        }

        // 加载用户权限
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().toUpperCase()));

        // 加载 RBAC 角色权限
        if (roleMapper != null) {
            List<String> roleCodes = roleMapper.selectRoleCodesByUserId(user.getId());
            for (String roleCode : roleCodes) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + roleCode.toUpperCase()));
            }
        }

        return User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .authorities(authorities)
                .build();
    }

    /**
     * 通过 SSO provider 和 subject 加载用户（用于 OAuth2）
     */
    public UserDetails loadUserBySsoProvider(String provider, String subject) {
        // 从 preference JSON 字段中匹配 provider 和 subject
        // 这里简化实现：通过用户名加载
        return loadUserByUsername(subject);
    }
}

package com.simon.agentcraft.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.security.rbac.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spring Security 用户详情服务实现
 * 加载用户时同时加载角色和权限
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserMapper sysUserMapper;
    private final RoleMapper roleMapper;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, username)
                        .eq(SysUser::getDeleted, 0)
        );

        if (user == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }

        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new UsernameNotFoundException("账号已被禁用");
        }

        // 加载用户角色和权限
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        // 基础角色（历史脏数据缺少角色时按最小权限 user 处理）
        String baseRole = StringUtils.hasText(user.getRole()) ? user.getRole() : "user";
        authorities.add(new SimpleGrantedAuthority("ROLE_" + baseRole.toUpperCase(Locale.ROOT)));
        // RBAC 角色
        List<String> roleCodes = roleMapper.selectRoleCodesByUserId(user.getId());
        for (String roleCode : roleCodes) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + roleCode.toUpperCase(Locale.ROOT)));
        }

        return User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .authorities(authorities)
                .build();
    }
}

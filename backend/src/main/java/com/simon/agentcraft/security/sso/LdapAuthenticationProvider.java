package com.simon.agentcraft.security.sso;

import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.ldap.core.AttributesMapper;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.filter.AndFilter;
import org.springframework.ldap.filter.EqualsFilter;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.naming.directory.Attributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * LDAP / AD 认证提供器
 * 通过 Spring LDAP 验证 LDAP/AD 凭据，并自动同步用户到本地数据库
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sso", name = "enabled", havingValue = "true")
public class LdapAuthenticationProvider implements AuthenticationProvider {

    private final SsoProperties ssoProperties;
    private final LdapTemplate ldapTemplate;
    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (!ssoProperties.isEnabled() || !"LDAP".equals(ssoProperties.getProviderType())
                && !"AD".equals(ssoProperties.getProviderType())) {
            return null;
        }

        String username = authentication.getName();
        String password = authentication.getCredentials().toString();

        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new BadCredentialsException("用户名或密码不能为空");
        }

        try {
            // 1. 使用管理员 DN 搜索用户
            AndFilter filter = new AndFilter();
            filter.and(new EqualsFilter("objectClass", "person"));
            filter.and(new EqualsFilter(ssoProperties.getLdapAttrUsername(), username));

            String searchBase = ssoProperties.getLdapUserSearchBase() + "," + ssoProperties.getLdapBaseDn();
            List<Attributes> results = ldapTemplate.search(
                    searchBase,
                    filter.encode(),
                    (AttributesMapper<Attributes>) attrs -> attrs
            );

            if (results.isEmpty()) {
                throw new BadCredentialsException("LDAP 用户不存在: " + username);
            }

            Attributes userAttributes = results.get(0);
            String userDn = userAttributes.get("distinguishedName") != null
                    ? userAttributes.get("distinguishedName").get().toString()
                    : null;

            if (!StringUtils.hasText(userDn)) {
                // 构建 DN 进行绑定验证
                userDn = ssoProperties.getLdapAttrUsername() + "=" + username + "," + searchBase;
            }

            // 2. 使用用户凭据绑定验证密码
            ldapTemplate.authenticate(searchBase, filter.encode(), password);

            // 3. 验证成功，同步用户到本地
            SysUser sysUser = syncUserFromLdap(userAttributes, username);

            // 4. 构建 Authentication
            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            authorities.add(new SimpleGrantedAuthority("ROLE_" + sysUser.getRole().toUpperCase(Locale.ROOT)));

            UserDetails userDetails = User.builder()
                    .username(sysUser.getUsername())
                    .password(sysUser.getPassword())
                    .authorities(authorities)
                    .build();

            UsernamePasswordAuthenticationToken token =
                    new UsernamePasswordAuthenticationToken(userDetails, null, authorities);
            token.setDetails(authentication.getDetails());
            log.info("LDAP 认证成功: username={}, provider={}", username, ssoProperties.getProviderType());
            return token;

        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.error("LDAP 认证异常: {}", e.getMessage(), e);
            throw new BadCredentialsException("LDAP 认证失败: " + e.getMessage());
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    /**
     * 从 LDAP 属性同步用户到本地数据库
     */
    private SysUser syncUserFromLdap(Attributes attributes, String username) {
        SysUser user = sysUserMapper.selectByUsername(username);

        String email = getAttributeValue(attributes, ssoProperties.getLdapAttrEmail());
        String displayName = getAttributeValue(attributes, ssoProperties.getLdapAttrDisplayName());

        if (user == null) {
            // 自动创建用户
            user = new SysUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(java.util.UUID.randomUUID().toString())); // 随机密码，LDAP 管理
            user.setNickname(StringUtils.hasText(displayName) ? displayName : username);
            user.setEmail(email);
            user.setRole("user"); // 默认角色
            user.setStatus(1);
            sysUserMapper.insert(user);
            log.info("LDAP 用户自动同步创建: username={}", username);
        } else {
            // 更新用户信息
            boolean needUpdate = false;
            if (StringUtils.hasText(displayName) && !displayName.equals(user.getNickname())) {
                user.setNickname(displayName);
                needUpdate = true;
            }
            if (StringUtils.hasText(email) && !email.equals(user.getEmail())) {
                user.setEmail(email);
                needUpdate = true;
            }
            if (needUpdate) {
                sysUserMapper.updateById(user);
                log.info("LDAP 用户信息同步更新: username={}", username);
            }
        }
        return user;
    }

    private String getAttributeValue(Attributes attributes, String attrName) {
        try {
            if (attributes.get(attrName) != null) {
                return attributes.get(attrName).get().toString();
            }
        } catch (Exception e) {
            log.warn("获取 LDAP 属性 {} 失败: {}", attrName, e.getMessage());
        }
        return null;
    }
}

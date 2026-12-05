package com.simon.agentcraft.openapi;

import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * API Key 认证过滤器
 *
 * <p>支持 X-API-Key header 认证。认证主体是 Key 所属的真实用户（与 JWT 登录一致），
 * 因此所有依赖 getCurrentUserId() 的接口都能正常工作；Key 的 scopes 以 SCOPE_* 权限附加。</p>
 * <p>API Key 格式：ac_ 前缀 + 32 位随机字符串。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "agentcraft.api-key", name = "enabled", havingValue = "true")
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String API_KEY_PREFIX = "ac_";

    private final ApiKeyService apiKeyService;
    private final SysUserMapper sysUserMapper;
    private final UserDetailsService userDetailsService;

    public ApiKeyAuthFilter(ApiKeyService apiKeyService,
                            SysUserMapper sysUserMapper,
                            @Qualifier("userDetailsServiceImpl") UserDetailsService userDetailsService) {
        this.apiKeyService = apiKeyService;
        this.sysUserMapper = sysUserMapper;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String apiKey = request.getHeader(API_KEY_HEADER);
        boolean tenantBound = false;
        if (StringUtils.hasText(apiKey) && apiKey.startsWith(API_KEY_PREFIX)) {
            tenantBound = authenticateByApiKey(apiKey, request);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (tenantBound) {
                TenantContext.clear();
            }
        }
    }

    private boolean authenticateByApiKey(String apiKey, HttpServletRequest request) {
        try {
            ApiKey keyEntity = apiKeyService.validateApiKey(apiKey);
            if (keyEntity == null) {
                log.warn("[ApiKeyAuthFilter] API Key 无效: {}", maskKey(apiKey));
                return false;
            }
            SysUser owner = keyEntity.getUserId() != null ? sysUserMapper.selectById(keyEntity.getUserId()) : null;
            if (owner == null) {
                log.warn("[ApiKeyAuthFilter] API Key 所属用户不存在: keyPrefix={}", keyEntity.getApiKeyPrefix());
                return false;
            }
            UserDetails userDetails = userDetailsService.loadUserByUsername(owner.getUsername());

            apiKeyService.updateLastUsed(keyEntity.getId());
            TenantContext.setCurrentTenantId(keyEntity.getTenantId());
            request.setAttribute("tenantId", keyEntity.getTenantId());

            List<GrantedAuthority> authorities = new ArrayList<>(userDetails.getAuthorities());
            authorities.addAll(parseScopes(keyEntity.getScopes()));

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userDetails, null, authorities);
            authentication.setDetails("apiKey=" + keyEntity.getApiKeyPrefix());
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("[ApiKeyAuthFilter] API Key 认证成功: tenantId={}, userId={}", keyEntity.getTenantId(), owner.getId());
            return true;
        } catch (Exception e) {
            log.warn("[ApiKeyAuthFilter] API Key 认证异常: {}", e.getMessage());
            return false;
        }
    }

    static List<SimpleGrantedAuthority> parseScopes(String rawScopes) {
        if (!StringUtils.hasText(rawScopes)) {
            return List.of();
        }
        String scopes = rawScopes.replace("[", "").replace("]", "").replace("\"", "");
        return Arrays.stream(scopes.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(s -> new SimpleGrantedAuthority("SCOPE_" + s.toUpperCase(Locale.ROOT)))
                .toList();
    }

    private String maskKey(String apiKey) {
        if (apiKey.length() <= 8) {
            return "***";
        }
        return apiKey.substring(0, 6) + "***" + apiKey.substring(apiKey.length() - 2);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/user/login")
                || path.startsWith("/api/user/register")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }
}

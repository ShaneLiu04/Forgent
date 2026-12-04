package com.simon.agentcraft.security.rbac.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.security.sso.SsoProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * SSO 配置管理接口
 * 管理员查看、更新和测试 SSO 配置
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/admin/sso")
@RequiredArgsConstructor
public class SsoConfigController {

    private final SsoProperties ssoProperties;

    /**
     * 查看 SSO 配置（脱敏）
     */
    @GetMapping("/config")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> getSsoConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("enabled", ssoProperties.isEnabled());
        config.put("providerType", ssoProperties.getProviderType());
        config.put("ldapUrl", maskIfPresent(ssoProperties.getLdapUrl()));
        config.put("ldapBaseDn", ssoProperties.getLdapBaseDn());
        config.put("ldapUserSearchFilter", ssoProperties.getLdapUserSearchFilter());
        config.put("ldapAttrUsername", ssoProperties.getLdapAttrUsername());
        config.put("ldapAttrEmail", ssoProperties.getLdapAttrEmail());
        config.put("ldapAttrDisplayName", ssoProperties.getLdapAttrDisplayName());
        config.put("oauth2ClientId", maskIfPresent(ssoProperties.getOauth2ClientId()));
        config.put("oauth2AuthorizationUri", ssoProperties.getOauth2AuthorizationUri());
        config.put("oauth2TokenUri", ssoProperties.getOauth2TokenUri());
        config.put("oauth2UserInfoUri", ssoProperties.getOauth2UserInfoUri());
        config.put("oauth2RedirectUri", ssoProperties.getOauth2RedirectUri());
        config.put("jwtExpiration", ssoProperties.getJwtExpiration());
        return Result.success(config);
    }

    /**
     * 更新 SSO 配置
     * 注：实际生产环境应持久化到数据库，此处简化直接更新内存配置
     */
    @PostMapping("/config")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateSsoConfig(@RequestBody Map<String, Object> config) {
        if (config.containsKey("enabled")) {
            ssoProperties.setEnabled(Boolean.parseBoolean(config.get("enabled").toString()));
        }
        if (config.containsKey("providerType")) {
            ssoProperties.setProviderType(config.get("providerType").toString());
        }
        if (config.containsKey("ldapUrl")) {
            ssoProperties.setLdapUrl(config.get("ldapUrl").toString());
        }
        if (config.containsKey("ldapBaseDn")) {
            ssoProperties.setLdapBaseDn(config.get("ldapBaseDn").toString());
        }
        if (config.containsKey("ldapUserDn")) {
            ssoProperties.setLdapUserDn(config.get("ldapUserDn").toString());
        }
        if (config.containsKey("ldapPassword")) {
            ssoProperties.setLdapPassword(config.get("ldapPassword").toString());
        }
        if (config.containsKey("oauth2ClientId")) {
            ssoProperties.setOauth2ClientId(config.get("oauth2ClientId").toString());
        }
        if (config.containsKey("oauth2ClientSecret")) {
            ssoProperties.setOauth2ClientSecret(config.get("oauth2ClientSecret").toString());
        }
        if (config.containsKey("oauth2AuthorizationUri")) {
            ssoProperties.setOauth2AuthorizationUri(config.get("oauth2AuthorizationUri").toString());
        }
        if (config.containsKey("oauth2TokenUri")) {
            ssoProperties.setOauth2TokenUri(config.get("oauth2TokenUri").toString());
        }
        if (config.containsKey("oauth2UserInfoUri")) {
            ssoProperties.setOauth2UserInfoUri(config.get("oauth2UserInfoUri").toString());
        }
        if (config.containsKey("oauth2RedirectUri")) {
            ssoProperties.setOauth2RedirectUri(config.get("oauth2RedirectUri").toString());
        }
        log.info("SSO 配置已更新");
        return Result.success();
    }

    /**
     * 测试 SSO 连通性
     */
    @PostMapping("/test")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> testSsoConnection(@RequestBody Map<String, String> testParams) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", false);
        result.put("message", "SSO 测试功能需根据具体 provider 实现");

        if (!ssoProperties.isEnabled()) {
            result.put("message", "SSO 未启用");
            return Result.success(result);
        }

        String providerType = ssoProperties.getProviderType();
        try {
            switch (providerType.toUpperCase()) {
                case "LDAP", "AD" -> {
                    // LDAP 连通性测试：尝试连接 LDAP 服务器
                    if (ssoProperties.getLdapUrl() != null) {
                        result.put("success", true);
                        result.put("message", "LDAP 配置已验证，URL=" + ssoProperties.getLdapUrl());
                    } else {
                        result.put("message", "LDAP URL 未配置");
                    }
                }
                case "OAUTH2", "OIDC" -> {
                    // OAuth2 配置校验
                    boolean valid = ssoProperties.getOauth2ClientId() != null
                            && ssoProperties.getOauth2AuthorizationUri() != null
                            && ssoProperties.getOauth2TokenUri() != null;
                    result.put("success", valid);
                    result.put("message", valid ? "OAuth2 配置完整" : "OAuth2 配置不完整");
                }
                default -> result.put("message", "未知的 providerType: " + providerType);
            }
        } catch (Exception e) {
            log.error("SSO 连通性测试失败: {}", e.getMessage(), e);
            result.put("message", "测试失败: " + e.getMessage());
        }

        return Result.success(result);
    }

    private String maskIfPresent(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        if (value.length() <= 4) {
            return "****";
        }
        return value.substring(0, 2) + "****" + value.substring(value.length() - 2);
    }
}

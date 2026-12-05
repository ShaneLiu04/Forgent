package com.simon.agentcraft.security.sso;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * SSO 配置属性
 * 支持 LDAP / AD / OAuth2 / OIDC 四种模式
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "sso")
public class SsoProperties {

    /** 是否启用 SSO */
    private boolean enabled = false;

    /**
     * 认证提供方类型：
     * LDAP - LDAP 目录服务
     * AD - Active Directory
     * OAUTH2 - OAuth2 授权码模式
     * OIDC - OpenID Connect
     */
    private String providerType = "LDAP";

    // ===== LDAP / AD 配置 =====
    /** LDAP 服务器地址，如 ldap://localhost:389 或 ldaps://ad.example.com:636 */
    private String ldapUrl;

    /** LDAP 基础 DN，如 dc=example,dc=com */
    private String ldapBaseDn;

    /** LDAP 管理员 DN（用于搜索用户） */
    private String ldapUserDn;

    /** LDAP 管理员密码 */
    @lombok.ToString.Exclude
    private String ldapPassword;

    /** 用户搜索过滤器，如 (uid={0}) 或 (sAMAccountName={0}) */
    private String ldapUserSearchFilter = "(uid={0})";

    /** 用户搜索基础 DN */
    private String ldapUserSearchBase = "";

    /** 属性映射：用户名 */
    private String ldapAttrUsername = "uid";

    /** 属性映射：邮箱 */
    private String ldapAttrEmail = "mail";

    /** 属性映射：显示名 */
    private String ldapAttrDisplayName = "cn";

    // ===== OAuth2 / OIDC 配置 =====
    /** OAuth2 客户端ID */
    private String oauth2ClientId;

    /** OAuth2 客户端密钥 */
    @lombok.ToString.Exclude
    private String oauth2ClientSecret;

    /** 授权端点 */
    private String oauth2AuthorizationUri;

    /** Token 端点 */
    private String oauth2TokenUri;

    /** 用户信息端点 */
    private String oauth2UserInfoUri;

    /** 回调地址 */
    private String oauth2RedirectUri;

    /** 登出地址 */
    private String oauth2LogoutUri;

    /** JWT 签名密钥（用于 SSO 生成的 JWT） */
    @lombok.ToString.Exclude
    private String jwtSecret;

    /** JWT 过期时间（毫秒） */
    private Long jwtExpiration = 86400000L;
}

package com.simon.agentcraft.security.sso;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.core.support.LdapContextSource;

/**
 * LDAP 配置类
 * 当 sso.enabled=true 且 sso.providerType=LDAP/AD 时生效
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sso", name = "enabled", havingValue = "true")
public class LdapConfig {

    private final SsoProperties ssoProperties;

    /**
     * LDAP 上下文源
     */
    @Bean
    @ConditionalOnProperty(prefix = "sso", name = "providerType", havingValue = "LDAP")
    public LdapContextSource ldapContextSource() {
        LdapContextSource contextSource = new LdapContextSource();
        contextSource.setUrl(ssoProperties.getLdapUrl());
        contextSource.setBase(ssoProperties.getLdapBaseDn());
        if (ssoProperties.getLdapUserDn() != null && !ssoProperties.getLdapUserDn().isEmpty()) {
            contextSource.setUserDn(ssoProperties.getLdapUserDn());
            contextSource.setPassword(ssoProperties.getLdapPassword());
        }
        contextSource.setPooled(false);
        log.info("LDAP 上下文源已配置: url={}", ssoProperties.getLdapUrl());
        return contextSource;
    }

    @Bean
    @ConditionalOnProperty(prefix = "sso", name = "providerType", havingValue = "AD")
    public LdapContextSource adContextSource() {
        LdapContextSource contextSource = new LdapContextSource();
        contextSource.setUrl(ssoProperties.getLdapUrl());
        contextSource.setBase(ssoProperties.getLdapBaseDn());
        if (ssoProperties.getLdapUserDn() != null && !ssoProperties.getLdapUserDn().isEmpty()) {
            contextSource.setUserDn(ssoProperties.getLdapUserDn());
            contextSource.setPassword(ssoProperties.getLdapPassword());
        }
        contextSource.setPooled(false);
        log.info("AD 上下文源已配置: url={}", ssoProperties.getLdapUrl());
        return contextSource;
    }

    @Bean
    @ConditionalOnProperty(prefix = "sso", name = "providerType", havingValue = "LDAP")
    public LdapTemplate ldapTemplate(LdapContextSource ldapContextSource) {
        return new LdapTemplate(ldapContextSource);
    }

    @Bean
    @ConditionalOnProperty(prefix = "sso", name = "providerType", havingValue = "AD")
    public LdapTemplate adTemplate(LdapContextSource adContextSource) {
        return new LdapTemplate(adContextSource);
    }
}

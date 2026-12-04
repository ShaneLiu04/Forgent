package com.simon.agentcraft.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.openapi.ApiKeyAuthFilter;
import com.simon.agentcraft.security.JwtAuthenticationFilter;
import com.simon.agentcraft.security.SharedTokenFilter;
import com.simon.agentcraft.security.sso.LdapAuthenticationProvider;
import com.simon.agentcraft.security.sso.OAuth2AuthenticationSuccessHandler;
import com.simon.agentcraft.security.sso.SsoProperties;
import jakarta.servlet.DispatcherType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Spring Security 配置
 *
 * <p>默认拒绝：除登录注册、健康检查等极少数入口外，所有接口都需要认证。
 * 机器对机器接口（告警 webhook、Prometheus 抓取）走共享令牌而不是公开放行。</p>
 *
 * <p>CSRF：认证 Cookie 设置了 SameSite=Lax，跨站 POST/PUT/DELETE 不会携带 Cookie；
 * 有副作用的接口均不使用 GET（会话流式接口除外，其输入受 Harness 输入审查约束）。</p>
 */
@Slf4j
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@Profile("!worker")
public class SecurityConfig {

    /** 无需任何认证的路径（保持最小化，新增前请评估是否真的需要匿名访问） */
    static final String[] PUBLIC_PATHS = {
            "/api/user/login",
            "/api/user/register",
            "/api/user/logout",
            "/api/user/forgot-password/**",
            "/actuator/health/**",
            "/actuator/info",
            "/api/tts/voices",
            "/api/watermark/enabled",
            "/login/oauth2/code/**"
    };

    /** 机器对机器入口：不走 JWT，由控制器自行校验 X-API-Key（常量时间比较）或 HMAC 回调签名 */
    static final String[] SELF_AUTHENTICATED_PATHS = {
            "/api/openclaw/tasks",
            "/api/openclaw/agents/callback"
    };

    static final String[] API_DOC_PATHS = {"/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**"};
    static final List<String> ALERT_PATHS = List.of("/api/internal/alerts/**");
    static final List<String> METRICS_PATHS = List.of("/actuator/prometheus");

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;
    private final ObjectMapper objectMapper;
    private final SsoProperties ssoProperties;
    private final LdapAuthenticationProvider ldapAuthenticationProvider;
    private final OAuth2AuthenticationSuccessHandler oAuth2AuthenticationSuccessHandler;
    private final ApiKeyAuthFilter apiKeyAuthFilter;
    private final PasswordEncoder passwordEncoder;

    @Value("${agentcraft.security.public-api-docs:false}")
    private boolean publicApiDocs;

    @Value("${agentcraft.security.alert-webhook-token:}")
    private String alertWebhookToken;

    @Value("${agentcraft.security.metrics-token:}")
    private String metricsToken;

    @Value("${agentcraft.security.cors-allowed-origins:${CORS_ALLOWED_ORIGINS:}}")
    private String corsAllowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          @Qualifier("userDetailsServiceImpl") UserDetailsService userDetailsService,
                          ObjectMapper objectMapper,
                          SsoProperties ssoProperties,
                          PasswordEncoder passwordEncoder,
                          @Autowired(required = false) LdapAuthenticationProvider ldapAuthenticationProvider,
                          @Autowired(required = false) OAuth2AuthenticationSuccessHandler oAuth2AuthenticationSuccessHandler,
                          @Autowired(required = false) ApiKeyAuthFilter apiKeyAuthFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.userDetailsService = userDetailsService;
        this.objectMapper = objectMapper;
        this.ssoProperties = ssoProperties;
        this.passwordEncoder = passwordEncoder;
        this.ldapAuthenticationProvider = ldapAuthenticationProvider;
        this.oAuth2AuthenticationSuccessHandler = oAuth2AuthenticationSuccessHandler;
        this.apiKeyAuthFilter = apiKeyAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        List<String> permitted = new ArrayList<>(List.of(PUBLIC_PATHS));
        permitted.addAll(List.of(SELF_AUTHENTICATED_PATHS));
        if (publicApiDocs) {
            permitted.addAll(List.of(API_DOC_PATHS));
        }
        // 共享令牌接口由 SharedTokenFilter 把关，Spring Security 层面放行
        permitted.addAll(ALERT_PATHS);
        permitted.addAll(METRICS_PATHS);

        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                    .contentTypeOptions(c -> { })
                    .frameOptions(f -> f.sameOrigin()))
            .authorizeHttpRequests(auth -> auth
                    .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                    .requestMatchers(permitted.toArray(String[]::new)).permitAll()
                    .requestMatchers("/api/v2/admin/**", "/api/admin/**").hasRole("ADMIN")
                    .anyRequest().authenticated()
            )
            .exceptionHandling(exceptions -> exceptions
                    .authenticationEntryPoint((request, response, ex) -> {
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                        response.setStatus(401);
                        response.getWriter().write(objectMapper.writeValueAsString(Result.error(ResultCode.UNAUTHORIZED)));
                    })
                    .accessDeniedHandler((request, response, ex) -> {
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                        response.setStatus(403);
                        response.getWriter().write(objectMapper.writeValueAsString(Result.error(ResultCode.FORBIDDEN)));
                    })
            );

        if (ssoProperties.isEnabled()) {
            configureSso(http);
        }

        http.addFilterBefore(sharedTokenFilter(), UsernamePasswordAuthenticationFilter.class);
        if (apiKeyAuthFilter != null) {
            http.addFilterBefore(apiKeyAuthFilter, UsernamePasswordAuthenticationFilter.class);
        }
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    SharedTokenFilter sharedTokenFilter() {
        return new SharedTokenFilter(List.of(
                new SharedTokenFilter.Rule("alert-webhook", ALERT_PATHS, alertWebhookToken, true),
                // 未配置 METRICS_TOKEN 时指标保持可抓取（仅建议在内网暴露 8080），配置后强制校验
                new SharedTokenFilter.Rule("metrics", METRICS_PATHS, metricsToken, false)
        ));
    }

    private void configureSso(HttpSecurity http) throws Exception {
        String providerType = ssoProperties.getProviderType().toUpperCase();
        switch (providerType) {
            case "LDAP", "AD" -> {
                if (ldapAuthenticationProvider != null) {
                    http.authenticationProvider(ldapAuthenticationProvider);
                } else {
                    log.warn("LDAP 认证提供者未配置，无法启用 LDAP SSO");
                }
            }
            case "OAUTH2", "OIDC" -> {
                if (oAuth2AuthenticationSuccessHandler != null) {
                    http.oauth2Login(oauth2 -> oauth2
                            .loginPage("/api/user/login")
                            .successHandler(oAuth2AuthenticationSuccessHandler));
                } else {
                    log.warn("OAuth2 认证处理器未配置，无法启用 OAuth2 SSO");
                }
            }
            default -> log.warn("未知的 SSO providerType: {}", providerType);
        }
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    /**
     * 禁止 JwtAuthenticationFilter 作为普通 Servlet Filter 自动注册，避免在安全链之外重复执行。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @ConditionalOnBean(ApiKeyAuthFilter.class)
    public FilterRegistrationBean<ApiKeyAuthFilter> apiKeyAuthFilterRegistration(ApiKeyAuthFilter filter) {
        FilterRegistrationBean<ApiKeyAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "Accept", "X-API-Key"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    List<String> allowedOrigins() {
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            return List.of("http://localhost", "http://localhost:5173", "http://127.0.0.1:5173");
        }
        return List.of(corsAllowedOrigins.split(",")).stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}

package com.simon.agentcraft.security.sso;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/**
 * OAuth2 / OIDC 登录成功处理器
 * 从 OAuth2 UserInfo 获取用户信息，自动创建或更新本地用户，生成 JWT 并写回 Cookie
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sso", name = "enabled", havingValue = "true")
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final SysUserMapper sysUserMapper;
    private final JwtUtils jwtUtils;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${agentcraft.security.cookie-secure:false}")
    private boolean cookieSecure;

    // 常见 OAuth2 属性映射
    private static final String[] EMAIL_KEYS = {"email", "mail", "email_address"};
    private static final String[] NAME_KEYS = {"name", "displayName", "nickname", "preferred_username", "login"};
    private static final String[] AVATAR_KEYS = {"avatar_url", "avatar", "picture", "profile_image", "image"};

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        try {
            OAuth2AuthenticationToken oauthToken = (OAuth2AuthenticationToken) authentication;
            OAuth2User oauth2User = oauthToken.getPrincipal();
            Map<String, Object> attributes = oauth2User.getAttributes();

            String provider = oauthToken.getAuthorizedClientRegistrationId();
            String email = extractAttribute(attributes, EMAIL_KEYS);
            String name = extractAttribute(attributes, NAME_KEYS);
            String avatar = extractAttribute(attributes, AVATAR_KEYS);
            String subject = oauth2User.getName(); // OAuth2 provider 的唯一标识

            // 使用 email 或 subject 作为用户名
            String username = StringUtils.hasText(email) ? email : subject;

            // 同步用户到本地
            SysUser sysUser = syncUserFromOAuth2(username, email, name, avatar, provider);

            // 生成 JWT
            String jwt = jwtUtils.generateToken(sysUser.getId(), sysUser.getUsername(), sysUser.getRole());

            // 写入 HttpOnly Cookie（显式 SameSite，避免依赖浏览器默认值）
            ResponseCookie jwtCookie = ResponseCookie.from("access_token", jwt)
                    .httpOnly(true)
                    .secure(request.isSecure() || cookieSecure)
                    .path("/")
                    .maxAge(Duration.ofDays(1))
                    .sameSite("Lax")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, jwtCookie.toString());

            // 同时返回 JSON 响应（支持前端 AJAX）
            response.setContentType("application/json;charset=UTF-8");
            response.setStatus(200);

            java.util.Map<String, Object> result = new java.util.HashMap<>();
            // 令牌只放在 HttpOnly Cookie 中，不返回给前端脚本
            result.put("userId", sysUser.getId());
            result.put("username", sysUser.getUsername());
            result.put("role", sysUser.getRole());
            result.put("ssoProvider", provider);

            response.getWriter().write(objectMapper.writeValueAsString(Result.success(result)));
            log.info("OAuth2 登录成功: username={}, provider={}", username, provider);

        } catch (Exception e) {
            log.error("OAuth2 登录成功处理失败: {}", e.getMessage(), e);
            response.setStatus(500);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(Result.error("OAuth2 登录处理失败")));
        }
    }

    /**
     * 从 OAuth2 用户信息同步到本地数据库
     */
    private SysUser syncUserFromOAuth2(String username, String email, String name, String avatar, String provider) {
        SysUser user = sysUserMapper.selectByUsername(username);

        if (user == null) {
            // 自动创建用户
            user = new SysUser();
            user.setUsername(username);
            // SSO 用户不使用本地密码登录，但仍必须存储 BCrypt 哈希而不是明文
            user.setPassword(passwordEncoder.encode(java.util.UUID.randomUUID().toString()));
            user.setNickname(StringUtils.hasText(name) ? name : username);
            user.setEmail(email);
            user.setAvatar(avatar);
            user.setRole("user"); // 默认角色
            user.setStatus(1);
            // 标记为 SSO 用户；用 ObjectMapper 生成 JSON，避免用户名/提供商中的引号破坏结构
            var preference = objectMapper.createObjectNode();
            preference.put("ssoProvider", provider);
            preference.put("ssoSubject", username);
            user.setPreference(preference.toString());
            sysUserMapper.insert(user);
            log.info("OAuth2 用户自动同步创建: username={}, provider={}", username, provider);
        } else {
            // 更新用户信息
            boolean needUpdate = false;
            if (StringUtils.hasText(name) && !name.equals(user.getNickname())) {
                user.setNickname(name);
                needUpdate = true;
            }
            if (StringUtils.hasText(avatar) && !avatar.equals(user.getAvatar())) {
                user.setAvatar(avatar);
                needUpdate = true;
            }
            if (StringUtils.hasText(email) && !email.equals(user.getEmail())) {
                user.setEmail(email);
                needUpdate = true;
            }
            if (needUpdate) {
                sysUserMapper.updateById(user);
                log.info("OAuth2 用户信息同步更新: username={}", username);
            }
        }
        return user;
    }

    /**
     * 从属性 Map 中提取第一个匹配的值
     */
    private String extractAttribute(Map<String, Object> attributes, String[] keys) {
        for (String key : keys) {
            Object value = attributes.get(key);
            if (value != null) {
                return value.toString();
            }
        }
        return null;
    }
}

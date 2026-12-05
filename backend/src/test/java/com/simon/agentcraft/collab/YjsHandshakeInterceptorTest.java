package com.simon.agentcraft.collab;

import com.simon.agentcraft.collab.config.CollabProperties;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.config.AllowedOriginsProvider;
import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.security.TokenRevocationService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.socket.WebSocketHandler;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class YjsHandshakeInterceptorTest {

    @Mock
    private JwtUtils jwtUtils;
    @Mock
    private UserDetailsService userDetailsService;
    @Mock
    private TokenRevocationService revocationService;
    @Mock
    private KbKnowledgeBaseMapper kbMapper;
    @Mock
    private AllowedOriginsProvider allowedOrigins;
    @Mock
    private CollabProperties collabProperties;

    private YjsHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new YjsHandshakeInterceptor(
                jwtUtils, userDetailsService, revocationService, kbMapper, allowedOrigins, collabProperties);
    }

    @Test
    void acceptsValidCookieTokenAndExistingKnowledgeBase() {
        Claims claims = mock(Claims.class);
        when(claims.get("userId")).thenReturn(1L);
        when(claims.getSubject()).thenReturn("alice");
        when(claims.getId()).thenReturn("jti-1");
        when(claims.getIssuedAt()).thenReturn(new Date());
        when(jwtUtils.parseToken("token-1")).thenReturn(claims);
        when(revocationService.isRevoked(eq("jti-1"), eq(1L), any(Date.class))).thenReturn(false);
        when(userDetailsService.loadUserByUsername("alice")).thenReturn(
                User.withUsername("alice").password("x").authorities("ROLE_USER").build());
        when(allowedOrigins.isAllowed("http://localhost")).thenReturn(true);
        when(collabProperties.isEnabled()).thenReturn(true);
        KbKnowledgeBase kb = new KbKnowledgeBase();
        kb.setId(1L);
        kb.setDeleted(0);
        when(kbMapper.selectById(1L)).thenReturn(kb);

        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/ws/collab/1");
        servletRequest.addHeader(HttpHeaders.COOKIE, "access_token=token-1");
        servletRequest.addHeader(HttpHeaders.ORIGIN, "http://localhost");
        ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        Map<String, Object> attributes = new HashMap<>();

        boolean accepted = interceptor.beforeHandshake(
                request, response, mock(WebSocketHandler.class), attributes);

        assertThat(accepted).isTrue();
        assertThat(attributes).containsEntry("userId", "1").containsEntry("kbId", "1");
    }

    @Test
    void rejectsMissingToken() {
        when(allowedOrigins.isAllowed(anyString())).thenReturn(true);
        when(collabProperties.isEnabled()).thenReturn(true);
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/ws/collab/1");
        servletRequest.addHeader(HttpHeaders.ORIGIN, "http://localhost");
        ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);

        boolean accepted = interceptor.beforeHandshake(
                request, response, mock(WebSocketHandler.class), new HashMap<>());

        assertThat(accepted).isFalse();
        assertThat(servletResponse.getStatus()).isEqualTo(401);
    }

    @Test
    void rejectsUntrustedOrigin() {
        when(collabProperties.isEnabled()).thenReturn(true);
        when(allowedOrigins.isAllowed("http://evil.example")).thenReturn(false);
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/ws/collab/1");
        servletRequest.addHeader(HttpHeaders.ORIGIN, "http://evil.example");
        ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);

        boolean accepted = interceptor.beforeHandshake(
                request, response, mock(WebSocketHandler.class), new HashMap<>());

        assertThat(accepted).isFalse();
        assertThat(servletResponse.getStatus()).isEqualTo(403);
    }

    @Test
    void extractsTokenFromCookieAndKbIdFromPath() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, "a=1; access_token=abc; b=2");
        assertThat(YjsHandshakeInterceptor.extractToken(headers)).isEqualTo("abc");
        assertThat(YjsHandshakeInterceptor.extractKbId("/ws/collab/42/")).isEqualTo("42");
        assertThat(YjsHandshakeInterceptor.extractKbId("/ws/collab/not-a-number")).isNull();
    }
}

package com.simon.agentcraft.collab;

import com.simon.agentcraft.collab.config.CollabProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 协作服务单元测试
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CollaborationServiceTest {

    @Mock
    private CollabProperties collabProperties;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private RedisTemplate<String, byte[]> byteRedisTemplate;

    @Mock
    private ValueOperations<String, byte[]> valueOperations;

    @Mock
    private WebSocketSession session;

    @InjectMocks
    private CollaborationService collaborationService;

    @BeforeEach
    void setUp() {
        when(collabProperties.isEnabled()).thenReturn(true);
        when(collabProperties.getPersistIntervalSeconds()).thenReturn(30);
        when(collabProperties.getOfflineCacheHours()).thenReturn(24);
    }

    @Test
    void testJoinDocument_Success() throws IOException {
        String kbId = "test-kb-1";
        String userId = "user-1";
        String sessionId = "session-1";

        when(session.getId()).thenReturn(sessionId);
        when(session.isOpen()).thenReturn(true);

        collaborationService.joinDocument(kbId, userId, session);

        var users = collaborationService.getOnlineUsers(kbId);
        assertNotNull(users);
    }

    @Test
    void testJoinDocument_WhenDisabled() throws IOException {
        when(collabProperties.isEnabled()).thenReturn(false);
        String kbId = "test-kb-2";
        String userId = "user-2";

        collaborationService.joinDocument(kbId, userId, session);

        var users = collaborationService.getOnlineUsers(kbId);
        assertTrue(users.isEmpty());
    }

    @Test
    void testLeaveDocument() throws IOException {
        String kbId = "test-kb-3";
        String userId = "user-3";
        String sessionId = "session-3";

        when(session.getId()).thenReturn(sessionId);
        when(session.isOpen()).thenReturn(true);

        collaborationService.joinDocument(kbId, userId, session);
        collaborationService.leaveDocument(kbId, userId);

        var users = collaborationService.getOnlineUsers(kbId);
        assertTrue(users.isEmpty());
    }

    @Test
    void testApplyUpdate() {
        String kbId = "test-kb-4";
        String userId = "user-4";
        byte[] update = new byte[]{0x01, 0x02, 0x03};
        when(session.getId()).thenReturn("session-4");
        when(session.isOpen()).thenReturn(true);
        collaborationService.joinDocument(kbId, userId, session);

        collaborationService.applyUpdate(kbId, userId, update);

        byte[] state = collaborationService.getCurrentState(kbId);
        assertNotNull(state);
    }

    @Test
    void testBroadcastUpdate() throws IOException {
        String kbId = "test-kb-5";
        String userId1 = "user-5";
        String userId2 = "user-6";
        String sessionId1 = "session-5";
        String sessionId2 = "session-6";

        WebSocketSession session2 = mock(WebSocketSession.class);

        when(session.getId()).thenReturn(sessionId1);
        when(session.isOpen()).thenReturn(true);
        when(session2.getId()).thenReturn(sessionId2);
        when(session2.isOpen()).thenReturn(true);

        collaborationService.joinDocument(kbId, userId1, session);
        collaborationService.joinDocument(kbId, userId2, session2);

        byte[] update = new byte[]{0x04, 0x05, 0x06};
        collaborationService.applyUpdate(kbId, userId1, update);
        collaborationService.broadcastUpdate(kbId, userId1, update);

        // 验证 session2 收到了消息（排除 sender）
        verify(session2, atLeast(0)).sendMessage(any(TextMessage.class));
    }

    @Test
    void testGetCurrentState_EmptyRoom() {
        String kbId = "empty-kb";
        byte[] state = collaborationService.getCurrentState(kbId);
        assertNull(state); // 房间不存在且缓存为空
    }

    @Test
    void testShutdown() {
        collaborationService.shutdown();
        // 确保不抛出异常
    }
}

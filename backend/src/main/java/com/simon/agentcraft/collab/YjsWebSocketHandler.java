package com.simon.agentcraft.collab;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.collab.config.CollabProperties;
import com.simon.agentcraft.collab.dto.CollabAwarenessDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Yjs WebSocket 处理器 - 处理实时协作的同步消息
 * 支持消息类型：sync（状态同步）、awareness（用户感知）、update（增量更新）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class YjsWebSocketHandler extends TextWebSocketHandler {

    /** 单条消息最大字符数，避免超大 Base64/JSON 占用大量堆内存 */
    private static final int MAX_MESSAGE_CHARS = 1_000_000;
    /** 单次 Yjs 更新最大字节数 */
    private static final int MAX_UPDATE_BYTES = 512 * 1024;

    private final CollaborationService collaborationService;
    private final CollabProperties collabProperties;

    // 会话与用户/房间的映射
    private final ConcurrentHashMap<String, String> sessionToUser = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> sessionToKbId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> userColorMap = new ConcurrentHashMap<>();

    // 预定义的用户颜色池（用于区分不同用户光标）
    private static final String[] COLOR_POOL = {
            "#FF6B6B", "#4ECDC4", "#45B7D1", "#96CEB4", "#FFEAA7",
            "#DDA0DD", "#98D8C8", "#F7DC6F", "#BB8FCE", "#85C1E9"
    };

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        if (!collabProperties.isEnabled()) {
            log.warn("实时协作功能已关闭，拒绝 WebSocket 连接: {}", session.getId());
            try {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("协作功能已关闭"));
            } catch (IOException e) {
                log.error("关闭 WebSocket 连接失败", e);
            }
            return;
        }
        String userId = attribute(session, "userId");
        String kbId = attribute(session, "kbId");
        if (userId == null || kbId == null) {
            log.warn("WebSocket 会话缺少认证属性，拒绝连接: sessionId={}", session.getId());
            closePolicyViolation(session, "未认证的协作连接");
            return;
        }
        sessionToUser.put(session.getId(), userId);
        sessionToKbId.put(session.getId(), kbId);
        log.info("WebSocket 连接建立: sessionId={}, userId={}, kbId={}", session.getId(), userId, kbId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        if (payload == null || payload.length() > MAX_MESSAGE_CHARS) {
            log.warn("WebSocket 消息超过大小限制: sessionId={}, length={}",
                    session.getId(), payload == null ? 0 : payload.length());
            closePolicyViolation(session, "消息过大");
            return;
        }

        String userId = sessionToUser.get(session.getId());
        String kbId = sessionToKbId.get(session.getId());
        if (userId == null || kbId == null) {
            log.warn("收到未认证会话的消息: sessionId={}", session.getId());
            closePolicyViolation(session, "未认证的协作连接");
            return;
        }

        try {
            JSONObject json = JSON.parseObject(payload);
            String type = json.getString("type");
            String payloadKbId = json.getString("kbId");
            if (payloadKbId != null && !kbId.equals(payloadKbId)) {
                log.warn("WebSocket 消息中的 kbId 与握手路径不一致: sessionId={}, pathKbId={}, payloadKbId={}",
                        session.getId(), kbId, payloadKbId);
                return;
            }
            if (type == null) {
                log.warn("收到无效消息: 缺少 type");
                return;
            }

            switch (type) {
                case "sync":
                    handleSync(session, kbId, userId);
                    break;
                case "awareness":
                    handleAwareness(kbId, userId, json);
                    break;
                case "update":
                    handleUpdate(kbId, userId, json);
                    break;
                case "join":
                    handleJoin(session, kbId, userId);
                    break;
                case "leave":
                    handleLeave(kbId, userId);
                    break;
                default:
                    log.warn("未知消息类型: {}", type);
            }
        } catch (Exception e) {
            log.error("处理 WebSocket 消息失败: sessionId={}, error={}", session.getId(), e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String userId = sessionToUser.remove(session.getId());
        String kbId = sessionToKbId.remove(session.getId());
        if (userId != null && kbId != null) {
            collaborationService.leaveDocument(kbId, userId);
            log.info("WebSocket 连接关闭: userId={}, kbId={}, status={}", userId, kbId, status);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        String userId = sessionToUser.get(session.getId());
        String kbId = sessionToKbId.get(session.getId());
        log.error("WebSocket 传输错误: userId={}, kbId={}", userId, kbId, exception);
    }

    /**
     * 处理同步请求：发送当前完整状态
     */
    private void handleSync(WebSocketSession session, String kbId, String userId) {
        // joinDocument 内部会把当前状态发送给新会话，这里不再重复发送
        collaborationService.joinDocument(kbId, userId, session);
    }

    /**
     * 处理 Awareness 消息（用户光标、选区、状态）
     */
    private void handleAwareness(String kbId, String userId, JSONObject json) {
        JSONObject data = json.getJSONObject("data");
        if (data == null) {
            return;
        }
        CollabAwarenessDTO awareness = new CollabAwarenessDTO();
        awareness.setUserId(userId);
        awareness.setUserName(data.getString("userName"));
        awareness.setColor(getUserColor(userId));
        awareness.setCursorPosition(data.getInteger("cursorPosition"));
        awareness.setSelectionStart(data.getInteger("selectionStart"));
        awareness.setSelectionEnd(data.getInteger("selectionEnd"));
        awareness.setState(data.getString("state"));
        awareness.setTimestamp(System.currentTimeMillis());

        collaborationService.broadcastAwareness(kbId, awareness);
    }

    /**
     * 处理增量更新消息
     */
    private void handleUpdate(String kbId, String userId, JSONObject json) {
        String base64Data = json.getString("data");
        if (base64Data == null || base64Data.isEmpty()) {
            return;
        }
        try {
            byte[] update = Base64.getDecoder().decode(base64Data);
            if (update.length > MAX_UPDATE_BYTES) {
                log.warn("Yjs 更新超过大小限制: kbId={}, size={}", kbId, update.length);
                return;
            }
            collaborationService.applyUpdate(kbId, userId, update);
            collaborationService.broadcastUpdate(kbId, userId, update);
        } catch (IllegalArgumentException e) {
            log.warn("Base64 解码失败: {}", base64Data.substring(0, Math.min(50, base64Data.length())));
        }
    }

    /**
     * 处理用户加入
     */
    private void handleJoin(WebSocketSession session, String kbId, String userId) {
        collaborationService.joinDocument(kbId, userId, session);
        // 发送当前在线用户列表
        sendOnlineUsers(session, kbId);
    }

    /**
     * 处理用户离开
     */
    private void handleLeave(String kbId, String userId) {
        collaborationService.leaveDocument(kbId, userId);
    }

    /**
     * 发送在线用户列表给指定会话
     */
    private void sendOnlineUsers(WebSocketSession session, String kbId) {
        var users = collaborationService.getOnlineUsers(kbId);
        String message = JSON.toJSONString(Map.of(
                "type", "users",
                "kbId", kbId,
                "data", users
        ));
        try {
            session.sendMessage(new TextMessage(message));
        } catch (IOException e) {
            log.error("发送在线用户列表失败", e);
        }
    }

    /**
     * 为每个用户分配固定颜色
     */
    private String getUserColor(String userId) {
        return userColorMap.computeIfAbsent(userId, k ->
                COLOR_POOL[Math.floorMod(k.hashCode(), COLOR_POOL.length)]);
    }

    private static String attribute(WebSocketSession session, String name) {
        Object value = session.getAttributes().get(name);
        return value == null ? null : value.toString();
    }

    private static void closePolicyViolation(WebSocketSession session, String reason) {
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason(reason));
            }
        } catch (IOException e) {
            log.debug("关闭 WebSocket 连接失败: sessionId={}, err={}", session.getId(), e.getMessage());
        }
    }
}

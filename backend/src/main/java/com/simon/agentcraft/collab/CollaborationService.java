package com.simon.agentcraft.collab;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.collab.config.CollabProperties;
import com.simon.agentcraft.collab.dto.CollabAwarenessDTO;
import com.simon.agentcraft.collab.dto.CollabUserDTO;
import com.simon.agentcraft.collab.entity.CollaborativeDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import jakarta.annotation.PreDestroy;

/**
 * 协作服务 - 管理多人实时编辑文档的生命周期
 * 包含房间管理、消息广播、Awareness 同步、持久化
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollaborationService {

    private final CollabProperties collabProperties;
    private final StringRedisTemplate redisTemplate;
    private final RedisTemplate<String, byte[]> byteRedisTemplate;

    // 房间管理：kbId -> 房间上下文
    private final ConcurrentHashMap<String, CollabRoom> rooms = new ConcurrentHashMap<>();

    // 调度器用于定时持久化
    private final ScheduledExecutorService persistScheduler = Executors.newScheduledThreadPool(2,
            r -> {
                Thread t = new Thread(r, "collab-persist-" + System.nanoTime());
                t.setDaemon(true);
                return t;
            });

    /**
     * 关闭时清理资源
     */
    @PreDestroy
    public void shutdown() {
        log.info("协作服务关闭，持久化所有房间状态");
        for (CollabRoom room : rooms.values()) {
            persistRoomState(room);
        }
        persistScheduler.shutdown();
    }

    /**
     * 用户加入文档协作
     */
    public void joinDocument(String kbId, String userId, WebSocketSession session) {
        if (!collabProperties.isEnabled()) {
            log.warn("实时协作功能已关闭，用户 {} 无法加入房间 {}", userId, kbId);
            return;
        }

        CollabRoom room = rooms.computeIfAbsent(kbId, k -> {
            log.info("创建协作房间: kbId={}", kbId);
            CollabRoom newRoom = new CollabRoom(kbId);
            // 启动定时持久化任务
            persistScheduler.scheduleAtFixedRate(
                    () -> persistRoomState(newRoom),
                    collabProperties.getPersistIntervalSeconds(),
                    collabProperties.getPersistIntervalSeconds(),
                    TimeUnit.SECONDS
            );
            return newRoom;
        });

        room.addUser(userId, session);
        log.info("用户 {} 加入协作房间 {}，当前在线 {} 人", userId, kbId, room.getUserCount());

        // 发送当前文档状态给新用户
        sendCurrentState(kbId, session);
    }

    /**
     * 用户离开文档协作
     */
    public void leaveDocument(String kbId, String userId) {
        CollabRoom room = rooms.get(kbId);
        if (room == null) {
            return;
        }
        room.removeUser(userId);
        log.info("用户 {} 离开协作房间 {}，当前在线 {} 人", userId, kbId, room.getUserCount());

        // 广播用户离开 Awareness
        broadcastAwareness(kbId, buildLeaveAwareness(userId));

        // 如果房间为空，触发持久化
        if (room.getUserCount() == 0) {
            persistRoomState(room);
            rooms.remove(kbId);
            log.info("协作房间 {} 已清空，移除房间", kbId);
        }
    }

    /**
     * 应用编辑更新
     */
    public void applyUpdate(String kbId, String userId, byte[] update) {
        CollabRoom room = rooms.get(kbId);
        if (room == null) {
            log.warn("房间 {} 不存在，无法应用更新", kbId);
            return;
        }
        room.mergeUpdate(update);
        room.updateLastEditTime();
        room.setLastEditor(userId);
        log.debug("用户 {} 更新房间 {}，updateSize={} bytes", userId, kbId, update.length);
    }

    /**
     * 广播更新消息到房间（排除发送者）
     */
    public void broadcastUpdate(String kbId, String senderId, byte[] update) {
        CollabRoom room = rooms.get(kbId);
        if (room == null) {
            return;
        }
        String base64Update = Base64.getEncoder().encodeToString(update);
        String message = JSON.toJSONString(Map.of(
                "type", "update",
                "kbId", kbId,
                "senderId", senderId,
                "data", base64Update
        ));
        room.broadcast(message, senderId);
    }

    /**
     * 广播 Awareness 消息
     */
    public void broadcastAwareness(String kbId, CollabAwarenessDTO awareness) {
        CollabRoom room = rooms.get(kbId);
        if (room == null) {
            return;
        }
        // 更新房间内的用户状态
        room.updateUserAwareness(awareness.getUserId(), awareness);

        String message = JSON.toJSONString(Map.of(
                "type", "awareness",
                "kbId", kbId,
                "data", awareness
        ));
        room.broadcast(message, null);
        log.debug("广播 Awareness 到房间 {}: user={}", kbId, awareness.getUserId());
    }

    /**
     * 获取当前文档状态
     */
    public byte[] getCurrentState(String kbId) {
        CollabRoom room = rooms.get(kbId);
        if (room != null) {
            return room.getCurrentState();
        }
        // 从 Redis 或数据库加载
        return loadStateFromCache(kbId);
    }

    /**
     * 获取在线用户列表
     */
    public List<CollabUserDTO> getOnlineUsers(String kbId) {
        CollabRoom room = rooms.get(kbId);
        if (room == null) {
            return new ArrayList<>();
        }
        return room.getOnlineUsers();
    }

    /**
     * 发送当前状态给指定会话
     */
    private void sendCurrentState(String kbId, WebSocketSession session) {
        try {
            byte[] state = getCurrentState(kbId);
            if (state != null) {
                String base64State = Base64.getEncoder().encodeToString(state);
                String message = JSON.toJSONString(Map.of(
                        "type", "sync",
                        "kbId", kbId,
                        "data", base64State
                ));
                session.sendMessage(new TextMessage(message));
            }
        } catch (IOException e) {
            log.error("发送初始状态失败: kbId={}, sessionId={}", kbId, session.getId(), e);
        }
    }

    /**
     * 构建用户离开 Awareness
     */
    private CollabAwarenessDTO buildLeaveAwareness(String userId) {
        CollabAwarenessDTO dto = new CollabAwarenessDTO();
        dto.setUserId(userId);
        dto.setState("left");
        dto.setTimestamp(System.currentTimeMillis());
        return dto;
    }

    /**
     * 从缓存加载状态
     */
    private byte[] loadStateFromCache(String kbId) {
        try {
            String key = "collab:state:" + kbId;
            return byteRedisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("从 Redis 加载状态失败: {}", kbId, e);
            return null;
        }
    }

    /**
     * 持久化房间状态到 Redis/数据库
     */
    private void persistRoomState(CollabRoom room) {
        try {
            byte[] state = room.getCurrentState();
            if (state == null || state.length == 0) {
                return;
            }
            // 保存到 Redis
            String key = "collab:state:" + room.getKbId();
            byteRedisTemplate.opsForValue().set(key, state,
                    collabProperties.getOfflineCacheHours(), TimeUnit.HOURS);

            // 更新元数据
            String metaKey = "collab:meta:" + room.getKbId();
            Map<String, String> meta = new HashMap<>();
            meta.put("version", String.valueOf(room.getVersion()));
            meta.put("lastEditor", room.getLastEditor());
            meta.put("lastEditTime", room.getLastEditTime().toString());
            meta.put("userCount", String.valueOf(room.getUserCount()));
            redisTemplate.opsForHash().putAll(metaKey, meta);
            redisTemplate.expire(metaKey, collabProperties.getOfflineCacheHours(), TimeUnit.HOURS);

            log.info("持久化协作房间状态: kbId={}, stateSize={}, version={}",
                    room.getKbId(), state.length, room.getVersion());
        } catch (Exception e) {
            log.error("持久化房间状态失败: kbId={}", room.getKbId(), e);
        }
    }

    /**
     * 内部房间上下文类
     */
    private class CollabRoom {
        private final String kbId;
        private final ConcurrentHashMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, CollabAwarenessDTO> userAwareness = new ConcurrentHashMap<>();
        private final AtomicInteger version = new AtomicInteger(1);
        private volatile String lastEditor = "";
        private volatile LocalDateTime lastEditTime = LocalDateTime.now();
        // Yjs 状态累积缓冲区
        private final List<byte[]> updateBuffer = Collections.synchronizedList(new ArrayList<>());

        CollabRoom(String kbId) {
            this.kbId = kbId;
        }

        String getKbId() {
            return kbId;
        }

        int getUserCount() {
            return sessions.size();
        }

        int getVersion() {
            return version.get();
        }

        String getLastEditor() {
            return lastEditor;
        }

        LocalDateTime getLastEditTime() {
            return lastEditTime;
        }

        void addUser(String userId, WebSocketSession session) {
            sessions.put(userId, session);
        }

        void removeUser(String userId) {
            sessions.remove(userId);
            userAwareness.remove(userId);
        }

        void mergeUpdate(byte[] update) {
            updateBuffer.add(update);
            version.incrementAndGet();
        }

        byte[] getCurrentState() {
            // 返回所有更新的合并表示（实际应与 Yjs 状态合并）
            // 简化实现：返回最后一个更新或空
            if (updateBuffer.isEmpty()) {
                return new byte[0];
            }
            // 返回最后一条更新作为当前状态快照
            return updateBuffer.get(updateBuffer.size() - 1);
        }

        void updateLastEditTime() {
            this.lastEditTime = LocalDateTime.now();
        }

        void setLastEditor(String userId) {
            this.lastEditor = userId;
        }

        void updateUserAwareness(String userId, CollabAwarenessDTO awareness) {
            userAwareness.put(userId, awareness);
        }

        List<CollabUserDTO> getOnlineUsers() {
            List<CollabUserDTO> list = new ArrayList<>();
            for (Map.Entry<String, CollabAwarenessDTO> entry : userAwareness.entrySet()) {
                CollabAwarenessDTO awareness = entry.getValue();
                if (awareness != null && !"left".equals(awareness.getState())) {
                    CollabUserDTO dto = CollabUserDTO.fromAwareness(awareness, entry.getKey());
                    list.add(dto);
                }
            }
            return list;
        }

        void broadcast(String message, String excludeUserId) {
            for (Map.Entry<String, WebSocketSession> entry : sessions.entrySet()) {
                if (excludeUserId != null && excludeUserId.equals(entry.getKey())) {
                    continue;
                }
                WebSocketSession session = entry.getValue();
                if (session.isOpen()) {
                    try {
                        session.sendMessage(new TextMessage(message));
                    } catch (IOException e) {
                        log.warn("广播消息失败: userId={}, sessionId={}", entry.getKey(), session.getId());
                    }
                }
            }
        }
    }
}

package com.simon.agentcraft.negotiation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

/**
 * 协商引擎
 * <p>
 * 协调多个协商会话的生命周期管理，支持：
 * <ul>
 *   <li>启动协商（选择协议类型：合同网 / 投票）</li>
 *   <li>发送协商消息（通过 RabbitMQ 或内部总线）</li>
 *   <li>查询协商状态</li>
 *   <li>取消协商</li>
 *   <li>协商超时机制（默认 30 秒，超时自动选择当前最优方案）</li>
 * </ul>
 * 协商失败时回退到默认分配策略（由调用方处理）。
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NegotiationEngine {

    private final ContractNetProtocol contractNetProtocol;
    private final VotingProtocol votingProtocol;
    private final NegotiationMetrics negotiationMetrics;
    private final AgentCapabilityRegistry agentCapabilityRegistry;

    /** 协商会话状态存储：negotiationId → 会话状态 */
    private final Map<String, NegotiationSession> sessions = new ConcurrentHashMap<>();

    /** 超时调度器（单线程，处理所有协商超时） */
    private final ScheduledExecutorService timeoutScheduler = Executors.newScheduledThreadPool(2,
            r -> {
                Thread t = new Thread(r, "negotiation-timeout-");
                t.setDaemon(true);
                return t;
            });

    /** 默认协商超时时间（毫秒） */
    private static final long DEFAULT_TIMEOUT_MS = 30_000L;

    /**
     * 启动协商
     *
     * @param taskId          任务 ID
     * @param agents          参与协商的 Agent ID 列表
     * @param negotiationType 协商类型（CONTRACT_NET / VOTING）
     * @return 协商会话 ID
     */
    public String startNegotiation(String taskId, List<String> agents, NegotiationType negotiationType) {
        String negotiationId = negotiationType.name() + "-" + taskId + "-" + System.currentTimeMillis();
        NegotiationProtocol protocol = resolveProtocol(negotiationType);
        NegotiationProtocol.TaskContext context = new NegotiationProtocol.TaskContext(
                "Task " + taskId, Map.of(), Map.of(), (int) (DEFAULT_TIMEOUT_MS / 1000));
        protocol.initiate(taskId, agents, context);

        NegotiationSession session = new NegotiationSession(negotiationId, taskId, agents, negotiationType, protocol);
        sessions.put(negotiationId, session);

        // 注册超时任务：超时后自动选择当前最优方案
        ScheduledFuture<?> timeoutTask = timeoutScheduler.schedule(
                () -> handleTimeout(negotiationId), DEFAULT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        session.setTimeoutTask(timeoutTask);

        log.info("[NegotiationEngine] 启动协商: negotiationId={}, type={}, agents={}, timeoutMs={}",
                negotiationId, negotiationType, agents, DEFAULT_TIMEOUT_MS);
        negotiationMetrics.incrementNegotiationStarted(negotiationType.name());
        return negotiationId;
    }

    /**
     * 发送协商消息
     *
     * @param message 协商消息
     */
    public void sendMessage(NegotiationMessage message) {
        if (message == null || message.getNegotiationId() == null) {
            log.warn("[NegotiationEngine] 无效消息，忽略发送");
            return;
        }
        NegotiationSession session = sessions.get(message.getNegotiationId());
        if (session == null) {
            log.warn("[NegotiationEngine] 协商会话不存在，消息丢弃: negotiationId={}", message.getNegotiationId());
            return;
        }
        session.addMessage(message);
        log.debug("[NegotiationEngine] 消息已入队: negotiationId={}, type={}, sender={}",
                message.getNegotiationId(), message.getType(), message.getSenderId());
    }

    /**
     * 查询协商状态
     *
     * @param negotiationId 协商会话 ID
     * @return 协商状态
     */
    public NegotiationStatus getNegotiationStatus(String negotiationId) {
        NegotiationSession session = sessions.get(negotiationId);
        if (session == null) {
            return NegotiationStatus.NOT_FOUND;
        }
        return session.getStatus();
    }

    /**
     * 取消协商
     *
     * @param negotiationId 协商会话 ID
     */
    public void cancelNegotiation(String negotiationId) {
        NegotiationSession session = sessions.remove(negotiationId);
        if (session == null) {
            log.warn("[NegotiationEngine] 取消协商失败，会话不存在: negotiationId={}", negotiationId);
            return;
        }
        session.cancel();
        log.info("[NegotiationEngine] 协商已取消: negotiationId={}", negotiationId);
    }

    /**
     * 解决协商并返回结果
     *
     * @param negotiationId 协商会话 ID
     * @return 协商结果（若协商未完成则返回当前最优）
     */
    public NegotiationResult resolveNegotiation(String negotiationId) {
        NegotiationSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[NegotiationEngine] 无法解决不存在的协商: negotiationId={}", negotiationId);
            return NegotiationResult.builder()
                    .negotiationId(negotiationId)
                    .consensusRate(0.0)
                    .build();
        }
        NegotiationResult result = session.getProtocol().resolve(negotiationId);
        session.setStatus(NegotiationStatus.RESOLVED);
        sessions.remove(negotiationId);

        // 记录指标
        negotiationMetrics.recordNegotiationDuration(negotiationId, result.getDurationMs());
        negotiationMetrics.recordConsensusRate(session.getNegotiationType().name(), result.getConsensusRate());
        if (result.getWinnerId() == null) {
            negotiationMetrics.incrementNegotiationFailed(negotiationId);
        }

        log.info("[NegotiationEngine] 协商解决: negotiationId={}, winnerId={}, consensusRate={}",
                negotiationId, result.getWinnerId(), result.getConsensusRate());
        return result;
    }

    /**
     * 根据协商类型解析协议实现
     */
    private NegotiationProtocol resolveProtocol(NegotiationType type) {
        return switch (type) {
            case CONTRACT_NET -> contractNetProtocol;
            case VOTING -> votingProtocol;
        };
    }

    /**
     * 处理协商超时：自动选择当前最优方案
     */
    private void handleTimeout(String negotiationId) {
        NegotiationSession session = sessions.get(negotiationId);
        if (session == null || session.getStatus() != NegotiationStatus.RUNNING) {
            return;
        }
        log.warn("[NegotiationEngine] 协商超时，自动选择最优方案: negotiationId={}", negotiationId);
        session.setStatus(NegotiationStatus.TIMEOUT);
        NegotiationResult result = session.getProtocol().resolve(negotiationId);
        session.setTimeoutResult(result);
        negotiationMetrics.incrementNegotiationTimeout(negotiationId);
    }

    /**
     * 协商类型
     */
    public enum NegotiationType {
        /** 合同网协议（适用于 Agent 竞争单一任务） */
        CONTRACT_NET,
        /** 投票协议（适用于多 Agent 协作决策） */
        VOTING
    }

    /**
     * 协商状态
     */
    public enum NegotiationStatus {
        RUNNING, RESOLVED, TIMEOUT, CANCELLED, NOT_FOUND
    }

    /**
     * 协商会话
     */
    private static class NegotiationSession {
        private final String negotiationId;
        private final String taskId;
        private final List<String> agentIds;
        private final NegotiationType negotiationType;
        private final NegotiationProtocol protocol;
        private final long startTime;
        private final List<NegotiationMessage> messages = new CopyOnWriteArrayList<>();
        private volatile NegotiationStatus status = NegotiationStatus.RUNNING;
        private volatile ScheduledFuture<?> timeoutTask;
        private volatile NegotiationResult timeoutResult;

        NegotiationSession(String negotiationId, String taskId, List<String> agentIds,
                           NegotiationType negotiationType, NegotiationProtocol protocol) {
            this.negotiationId = negotiationId;
            this.taskId = taskId;
            this.agentIds = new ArrayList<>(agentIds);
            this.negotiationType = negotiationType;
            this.protocol = protocol;
            this.startTime = System.currentTimeMillis();
        }

        void addMessage(NegotiationMessage message) {
            messages.add(message);
        }

        void cancel() {
            status = NegotiationStatus.CANCELLED;
            if (timeoutTask != null && !timeoutTask.isDone()) {
                timeoutTask.cancel(false);
            }
        }

        String getNegotiationId() { return negotiationId; }
        String getTaskId() { return taskId; }
        List<String> getAgentIds() { return agentIds; }
        NegotiationType getNegotiationType() { return negotiationType; }
        NegotiationProtocol getProtocol() { return protocol; }
        long getStartTime() { return startTime; }
        NegotiationStatus getStatus() { return status; }
        void setStatus(NegotiationStatus status) { this.status = status; }
        void setTimeoutTask(ScheduledFuture<?> task) { this.timeoutTask = task; }
        NegotiationResult getTimeoutResult() { return timeoutResult; }
        void setTimeoutResult(NegotiationResult result) { this.timeoutResult = result; }
    }
}

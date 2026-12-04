package com.simon.agentcraft.negotiation;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;

/**
 * 合同网协议（Contract Net Protocol）实现
 * <p>
 * 经典的招标-投标-评标-授标流程：
 * <ol>
 *   <li>Manager 广播任务需求（announceTask）</li>
 *   <li>Agent 提交投标（submitBid）</li>
 *   <li>Manager 评估投标（evaluateBids）</li>
 *   <li>Manager 授标给最优 Agent（awardContract）</li>
 * </ol>
 * 适用于多 Agent 竞争同一任务的场景，确保最优 Agent 获得执行权。
 * </p>
 */
@Slf4j
@Component
public class ContractNetProtocol implements NegotiationProtocol {

    /** 协商会话存储：negotiationId → 会话状态 */
    private final Map<String, ContractSession> sessions = new ConcurrentHashMap<>();

    /** 投标存储：taskId → 投标列表 */
    private final Map<String, List<Bid>> bidRegistry = new ConcurrentHashMap<>();

    @Override
    public String initiate(String taskId, List<String> agentIds, TaskContext taskContext) {
        String negotiationId = "CNP-" + taskId + "-" + System.currentTimeMillis();
        ContractSession session = new ContractSession(negotiationId, taskId, agentIds, taskContext);
        sessions.put(negotiationId, session);
        log.info("[ContractNetProtocol] 发起合同网协商: negotiationId={}, taskId={}, agents={}",
                negotiationId, taskId, agentIds);
        return negotiationId;
    }

    @Override
    public void propose(String negotiationId, String agentId, Proposal proposal) {
        // 在合同网中，propose 等价于 submitBid
        ContractSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[ContractNetProtocol] 协商会话不存在: negotiationId={}", negotiationId);
            return;
        }
        submitBid(session.getTaskId(), agentId,
                new Bid(agentId, proposal.content(), proposal.score(), proposal.metadata()));
    }

    @Override
    public double evaluate(String negotiationId, String agentId, Proposal proposal) {
        // 合同网中评估基于投标得分，直接返回 proposal 自带分数
        return proposal.score();
    }

    @Override
    public VoteResult vote(String negotiationId, Map<String, Proposal> proposals) {
        // 合同网中投票即选择最高分投标
        if (proposals == null || proposals.isEmpty()) {
            return new VoteResult(null, null, Map.of(), false);
        }
        Map.Entry<String, Proposal> best = proposals.entrySet().stream()
                .max(Comparator.comparingDouble(e -> e.getValue().score()))
                .orElse(null);
        if (best == null) {
            return new VoteResult(null, null, Map.of(), false);
        }
        Map<String, Integer> distribution = new LinkedHashMap<>();
        distribution.put(best.getKey(), 1);
        return new VoteResult(best.getKey(), best.getValue(), distribution, true);
    }

    @Override
    public NegotiationResult resolve(String negotiationId) {
        ContractSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[ContractNetProtocol] 无法解决不存在的协商: negotiationId={}", negotiationId);
            return NegotiationResult.builder()
                    .negotiationId(negotiationId)
                    .winnerId(null)
                    .consensusRate(0.0)
                    .build();
        }
        long durationMs = System.currentTimeMillis() - session.getStartTime();
        List<Bid> bids = bidRegistry.getOrDefault(session.getTaskId(), List.of());
        if (bids.isEmpty()) {
            log.warn("[ContractNetProtocol] 协商无投标: negotiationId={}", negotiationId);
            return NegotiationResult.builder()
                    .negotiationId(negotiationId)
                    .durationMs(durationMs)
                    .consensusRate(0.0)
                    .build();
        }
        Bid winner = bids.stream().max(Comparator.comparingDouble(Bid::score)).orElse(null);
        if (winner == null) {
            return NegotiationResult.builder()
                    .negotiationId(negotiationId)
                    .durationMs(durationMs)
                    .consensusRate(0.0)
                    .build();
        }
        log.info("[ContractNetProtocol] 协商解决: negotiationId={}, winnerId={}, durationMs={}",
                negotiationId, winner.agentId(), durationMs);
        return NegotiationResult.builder()
                .negotiationId(negotiationId)
                .winnerId(winner.agentId())
                .winningProposal(new Proposal(winner.agentId(), winner.content(), winner.score(), winner.metadata()))
                .durationMs(durationMs)
                .consensusRate(1.0) // 合同网只有一个获胜者，视为完全共识
                .build();
    }

    /**
     * 广播任务需求（招标）
     *
     * @param taskId      任务 ID
     * @param requirements 任务需求描述
     */
    public void announceTask(String taskId, TaskRequirements requirements) {
        log.info("[ContractNetProtocol] 广播任务需求: taskId={}, requirements={}", taskId, requirements.description());
        bidRegistry.put(taskId, new CopyOnWriteArrayList<>());
    }

    /**
     * Agent 提交投标
     *
     * @param taskId  任务 ID
     * @param agentId 投标 Agent ID
     * @param bid     投标内容
     */
    public void submitBid(String taskId, String agentId, Bid bid) {
        List<Bid> bids = bidRegistry.computeIfAbsent(taskId, k -> new CopyOnWriteArrayList<>());
        bids.add(bid);
        log.info("[ContractNetProtocol] 收到投标: taskId={}, agentId={}, score={}",
                taskId, agentId, bid.score());
    }

    /**
     * 评估所有投标
     *
     * @param taskId 任务 ID
     * @param bids   投标列表
     * @return 按得分排序后的投标列表
     */
    public List<Bid> evaluateBids(String taskId, List<Bid> bids) {
        if (bids == null || bids.isEmpty()) {
            log.warn("[ContractNetProtocol] 无可评估投标: taskId={}", taskId);
            return List.of();
        }
        List<Bid> sorted = bids.stream()
                .sorted(Comparator.comparingDouble(Bid::score).reversed())
                .toList();
        log.info("[ContractNetProtocol] 投标评估完成: taskId={}, bidCount={}, bestScore={}",
                taskId, sorted.size(), sorted.get(0).score());
        return sorted;
    }

    /**
     * 授标给获胜 Agent
     *
     * @param taskId   任务 ID
     * @param winnerId 获胜 Agent ID
     */
    public void awardContract(String taskId, String winnerId) {
        log.info("[ContractNetProtocol] 授标: taskId={}, winnerId={}", taskId, winnerId);
    }

    /**
     * 任务需求描述
     */
    public record TaskRequirements(String description, Map<String, Object> criteria) {
        public TaskRequirements(String description) {
            this(description, Map.of());
        }
    }

    /**
     * 投标
     */
    public record Bid(String agentId, String content, double score, Map<String, Object> metadata) {
    }

    /**
     * 合同网会话状态
     */
    private static class ContractSession {
        private final String negotiationId;
        private final String taskId;
        private final List<String> agentIds;
        private final TaskContext taskContext;
        private final long startTime;

        ContractSession(String negotiationId, String taskId, List<String> agentIds, TaskContext taskContext) {
            this.negotiationId = negotiationId;
            this.taskId = taskId;
            this.agentIds = new ArrayList<>(agentIds);
            this.taskContext = taskContext;
            this.startTime = System.currentTimeMillis();
        }

        String getNegotiationId() { return negotiationId; }
        String getTaskId() { return taskId; }
        List<String> getAgentIds() { return agentIds; }
        TaskContext getTaskContext() { return taskContext; }
        long getStartTime() { return startTime; }
    }
}

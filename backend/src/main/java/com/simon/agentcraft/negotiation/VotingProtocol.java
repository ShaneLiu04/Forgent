package com.simon.agentcraft.negotiation;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 投票协议（Voting Protocol）实现
 * <p>
 * 支持多 Agent 对多个方案进行投票，内置三种计票机制：
 * <ul>
 *   <li><b>多数投票（PLURALITY）</b>：得票最多的方案获胜</li>
 *   <li><b>加权投票（WEIGHTED）</b>：按 Agent 能力权重加权计票</li>
 *   <li><b>Borda 计数法（BORDA）</b>：按排名赋分，总分最高者获胜</li>
 * </ul>
 * 适用于多 Agent 协作时需要共同决策执行方案的场景。
 * </p>
 */
@Slf4j
@Component
public class VotingProtocol implements NegotiationProtocol {

    /** 协商会话存储 */
    private final Map<String, VotingSession> sessions = new ConcurrentHashMap<>();

    /** 投票存储：negotiationId → (agentId → Vote) */
    private final Map<String, Map<String, Vote>> voteRegistry = new ConcurrentHashMap<>();

    /** Agent 能力权重注册表（外部注入） */
    private final Map<String, Double> agentWeights = new ConcurrentHashMap<>();

    @Override
    public String initiate(String taskId, List<String> agentIds, TaskContext taskContext) {
        String negotiationId = "VOT-" + taskId + "-" + System.currentTimeMillis();
        VotingSession session = new VotingSession(negotiationId, taskId, agentIds, taskContext);
        sessions.put(negotiationId, session);
        voteRegistry.put(negotiationId, new ConcurrentHashMap<>());
        log.info("[VotingProtocol] 发起投票协商: negotiationId={}, taskId={}, agents={}",
                negotiationId, taskId, agentIds);
        return negotiationId;
    }

    @Override
    public void propose(String negotiationId, String agentId, Proposal proposal) {
        VotingSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[VotingProtocol] 协商会话不存在: negotiationId={}", negotiationId);
            return;
        }
        session.addProposal(agentId, proposal);
        log.info("[VotingProtocol] 收到提议: negotiationId={}, agentId={}, score={}",
                negotiationId, agentId, proposal.score());
    }

    @Override
    public double evaluate(String negotiationId, String agentId, Proposal proposal) {
        return proposal.score();
    }

    @Override
    public VoteResult vote(String negotiationId, Map<String, Proposal> proposals) {
        VotingSession session = sessions.get(negotiationId);
        if (session == null || proposals == null || proposals.isEmpty()) {
            return new VoteResult(null, null, Map.of(), false);
        }
        Map<String, Vote> votes = voteRegistry.getOrDefault(negotiationId, Map.of());
        if (votes.isEmpty()) {
            // 无投票时，按默认权重选择最高分
            Map.Entry<String, Proposal> best = proposals.entrySet().stream()
                    .max(Comparator.comparingDouble(e -> e.getValue().score()))
                    .orElse(null);
            if (best == null) {
                return new VoteResult(null, null, Map.of(), false);
            }
            Map<String, Integer> dist = new LinkedHashMap<>();
            dist.put(best.getKey(), 1);
            return new VoteResult(best.getKey(), best.getValue(), dist, false);
        }
        return tallyByMode(negotiationId, session.getVotingMode(), proposals, votes);
    }

    @Override
    public NegotiationResult resolve(String negotiationId) {
        VotingSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[VotingProtocol] 无法解决不存在的协商: negotiationId={}", negotiationId);
            return NegotiationResult.builder().negotiationId(negotiationId).consensusRate(0.0).build();
        }
        long durationMs = System.currentTimeMillis() - session.getStartTime();
        Map<String, Proposal> proposals = session.getProposals();
        VoteResult voteResult = vote(negotiationId, proposals);
        double consensusRate = voteResult.consensus() ? 1.0 : calculateConsensusRate(voteResult.voteDistribution());
        log.info("[VotingProtocol] 协商解决: negotiationId={}, winnerId={}, durationMs={}, consensusRate={}",
                negotiationId, voteResult.winnerId(), durationMs, consensusRate);
        return NegotiationResult.builder()
                .negotiationId(negotiationId)
                .winnerId(voteResult.winnerId())
                .winningProposal(voteResult.winningProposal())
                .voteDistribution(voteResult.voteDistribution())
                .durationMs(durationMs)
                .consensusRate(consensusRate)
                .build();
    }

    /**
     * 投票
     *
     * @param negotiationId 协商会话 ID
     * @param agentId       投票 Agent ID
     * @param vote          投票内容
     */
    public void castVote(String negotiationId, String agentId, Vote vote) {
        voteRegistry.computeIfAbsent(negotiationId, k -> new ConcurrentHashMap<>()).put(agentId, vote);
        log.info("[VotingProtocol] 收到投票: negotiationId={}, agentId={}, target={}",
                negotiationId, agentId, vote.targetAgentId());
    }

    /**
     * 计票
     *
     * @param negotiationId 协商会话 ID
     * @return 投票结果
     */
    public VoteResult tallyVotes(String negotiationId) {
        VotingSession session = sessions.get(negotiationId);
        if (session == null) {
            log.warn("[VotingProtocol] 计票失败，会话不存在: negotiationId={}", negotiationId);
            return new VoteResult(null, null, Map.of(), false);
        }
        Map<String, Proposal> proposals = session.getProposals();
        Map<String, Vote> votes = voteRegistry.getOrDefault(negotiationId, Map.of());
        return tallyByMode(negotiationId, session.getVotingMode(), proposals, votes);
    }

    /**
     * 设置 Agent 权重（用于加权投票模式）
     *
     * @param agentId Agent ID
     * @param weight  权重值
     */
    public void setAgentWeight(String agentId, double weight) {
        agentWeights.put(agentId, weight);
        log.debug("[VotingProtocol] 设置 Agent 权重: agentId={}, weight={}", agentId, weight);
    }

    /**
     * 设置协商会话的投票模式
     *
     * @param negotiationId 协商会话 ID
     * @param mode          投票模式
     */
    public void setVotingMode(String negotiationId, VotingMode mode) {
        VotingSession session = sessions.get(negotiationId);
        if (session != null) {
            session.setVotingMode(mode);
        }
    }

    /**
     * 按指定模式计票
     */
    private VoteResult tallyByMode(String negotiationId, VotingMode mode,
                                    Map<String, Proposal> proposals, Map<String, Vote> votes) {
        return switch (mode) {
            case PLURALITY -> tallyPlurality(proposals, votes);
            case WEIGHTED -> tallyWeighted(proposals, votes);
            case BORDA -> tallyBorda(proposals, votes);
        };
    }

    /**
     * 多数投票：简单计票，得票最多者获胜
     */
    private VoteResult tallyPlurality(Map<String, Proposal> proposals, Map<String, Vote> votes) {
        Map<String, Integer> counts = new HashMap<>();
        for (Vote vote : votes.values()) {
            counts.merge(vote.targetAgentId(), 1, Integer::sum);
        }
        if (counts.isEmpty()) {
            return fallbackToBestScore(proposals);
        }
        String winner = counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        boolean consensus = counts.size() == 1;
        return new VoteResult(winner, winner != null ? proposals.get(winner) : null, counts, consensus);
    }

    /**
     * 加权投票：按 Agent 能力权重加权计票
     */
    private VoteResult tallyWeighted(Map<String, Proposal> proposals, Map<String, Vote> votes) {
        Map<String, Double> weightedScores = new HashMap<>();
        for (Map.Entry<String, Vote> entry : votes.entrySet()) {
            String agentId = entry.getKey();
            Vote vote = entry.getValue();
            double weight = agentWeights.getOrDefault(agentId, 1.0);
            weightedScores.merge(vote.targetAgentId(), weight, Double::sum);
        }
        if (weightedScores.isEmpty()) {
            return fallbackToBestScore(proposals);
        }
        String winner = weightedScores.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        Map<String, Integer> distribution = weightedScores.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        e -> (int) Math.round(e.getValue()),
                        (a, b) -> a, LinkedHashMap::new));
        boolean consensus = weightedScores.size() == 1;
        return new VoteResult(winner, winner != null ? proposals.get(winner) : null, distribution, consensus);
    }

    /**
     * Borda 计数法：按排名赋分（第一名 n 分，第二名 n-1 分...）
     */
    private VoteResult tallyBorda(Map<String, Proposal> proposals, Map<String, Vote> votes) {
        Map<String, Integer> bordaScores = new HashMap<>();
        int n = proposals.size();
        for (Vote vote : votes.values()) {
            List<String> ranking = vote.ranking();
            if (ranking == null || ranking.isEmpty()) {
                // 单目标投票，按第一名处理
                bordaScores.merge(vote.targetAgentId(), n, Integer::sum);
                continue;
            }
            for (int i = 0; i < ranking.size(); i++) {
                int points = Math.max(n - i, 0);
                bordaScores.merge(ranking.get(i), points, Integer::sum);
            }
        }
        if (bordaScores.isEmpty()) {
            return fallbackToBestScore(proposals);
        }
        String winner = bordaScores.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        boolean consensus = bordaScores.size() == 1;
        return new VoteResult(winner, winner != null ? proposals.get(winner) : null, bordaScores, consensus);
    }

    /**
     * 无投票时回退到按 proposal score 选择最优
     */
    private VoteResult fallbackToBestScore(Map<String, Proposal> proposals) {
        Map.Entry<String, Proposal> best = proposals.entrySet().stream()
                .max(Comparator.comparingDouble(e -> e.getValue().score()))
                .orElse(null);
        if (best == null) {
            return new VoteResult(null, null, Map.of(), false);
        }
        Map<String, Integer> dist = new LinkedHashMap<>();
        dist.put(best.getKey(), 1);
        return new VoteResult(best.getKey(), best.getValue(), dist, false);
    }

    /**
     * 计算共识率（最高票数 / 总票数）
     */
    private double calculateConsensusRate(Map<String, Integer> distribution) {
        if (distribution == null || distribution.isEmpty()) return 0.0;
        int total = distribution.values().stream().mapToInt(Integer::intValue).sum();
        int max = distribution.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return total > 0 ? (double) max / total : 0.0;
    }

    /**
     * 投票模式
     */
    public enum VotingMode {
        /** 多数投票 */
        PLURALITY,
        /** 加权投票 */
        WEIGHTED,
        /** Borda 计数法 */
        BORDA
    }

    /**
     * 投票内容
     */
    public record Vote(String agentId, String targetAgentId, List<String> ranking) {
        public Vote(String agentId, String targetAgentId) {
            this(agentId, targetAgentId, List.of(targetAgentId));
        }
    }

    /**
     * 投票会话状态
     */
    private static class VotingSession {
        private final String negotiationId;
        private final String taskId;
        private final List<String> agentIds;
        private final TaskContext taskContext;
        private final long startTime;
        private final Map<String, Proposal> proposals = new ConcurrentHashMap<>();
        private volatile VotingMode votingMode = VotingMode.PLURALITY;

        VotingSession(String negotiationId, String taskId, List<String> agentIds, TaskContext taskContext) {
            this.negotiationId = negotiationId;
            this.taskId = taskId;
            this.agentIds = new ArrayList<>(agentIds);
            this.taskContext = taskContext;
            this.startTime = System.currentTimeMillis();
        }

        void addProposal(String agentId, Proposal proposal) {
            proposals.put(agentId, proposal);
        }

        void setVotingMode(VotingMode mode) {
            this.votingMode = mode;
        }

        String getNegotiationId() { return negotiationId; }
        String getTaskId() { return taskId; }
        List<String> getAgentIds() { return agentIds; }
        TaskContext getTaskContext() { return taskContext; }
        long getStartTime() { return startTime; }
        Map<String, Proposal> getProposals() { return proposals; }
        VotingMode getVotingMode() { return votingMode; }
    }
}

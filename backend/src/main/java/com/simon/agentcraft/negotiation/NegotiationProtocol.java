package com.simon.agentcraft.negotiation;

import java.util.List;
import java.util.Map;

/**
 * 协商协议接口
 * <p>
 * 定义多 Agent 协商的标准生命周期：发起、提议、评估、投票、解决。
 * 具体实现类（如合同网协议、投票协议）需实现此接口以接入统一的协商引擎。
 * </p>
 */
public interface NegotiationProtocol {

    /**
     * 发起协商
     *
     * @param taskId        任务 ID
     * @param agentIds      参与协商的 Agent ID 列表
     * @param taskContext   任务上下文（包含需求描述、约束条件等）
     * @return 协商会话 ID
     */
    String initiate(String taskId, List<String> agentIds, TaskContext taskContext);

    /**
     * 提交提议
     *
     * @param negotiationId 协商会话 ID
     * @param agentId       提议 Agent ID
     * @param proposal      提议内容
     */
    void propose(String negotiationId, String agentId, Proposal proposal);

    /**
     * 评估提议
     *
     * @param negotiationId 协商会话 ID
     * @param agentId       评估 Agent ID
     * @param proposal      待评估的提议
     * @return 评估得分（0.0 ~ 1.0）
     */
    double evaluate(String negotiationId, String agentId, Proposal proposal);

    /**
     * 投票选择最优方案
     *
     * @param negotiationId 协商会话 ID
     * @param proposals     所有候选方案（Agent ID → 方案）
     * @return 投票结果
     */
    VoteResult vote(String negotiationId, Map<String, Proposal> proposals);

    /**
     * 解决协商，返回最终方案
     *
     * @param negotiationId 协商会话 ID
     * @return 协商结果（包含获胜方案、协商时长、共识率等）
     */
    NegotiationResult resolve(String negotiationId);

    /**
     * 任务上下文（协商发起时传递的参数）
     */
    record TaskContext(String description, Map<String, Object> requirements,
                       Map<String, Object> constraints, int timeoutSeconds) {
        public TaskContext(String description) {
            this(description, Map.of(), Map.of(), 30);
        }
    }

    /**
     * 提议（方案）
     */
    record Proposal(String agentId, String content, double score,
                    Map<String, Object> metadata) {
        public Proposal(String agentId, String content, double score) {
            this(agentId, content, score, Map.of());
        }
    }

    /**
     * 投票结果
     */
    record VoteResult(String winnerId, Proposal winningProposal,
                      Map<String, Integer> voteDistribution, boolean consensus) {
    }
}

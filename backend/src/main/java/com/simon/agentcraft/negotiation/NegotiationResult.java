package com.simon.agentcraft.negotiation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 协商结果
 * <p>
 * 记录一次协商的最终产出，包括获胜 Agent、获胜方案、投票分布、协商时长和共识率。
 * 用于 SwarmOrchestrator 决策后续任务分配。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NegotiationResult {

    /** 协商会话 ID */
    private String negotiationId;

    /** 获胜 Agent ID */
    private String winnerId;

    /** 获胜方案 */
    private NegotiationProtocol.Proposal winningProposal;

    /** 投票分布（Agent ID → 得票数/得分） */
    private Map<String, Integer> voteDistribution;

    /** 协商耗时（毫秒） */
    private long durationMs;

    /** 共识率（0.0 ~ 1.0，所有 Agent 一致同意为 1.0） */
    private double consensusRate;

    /**
     * 检查协商是否成功（有获胜者）
     *
     * @return 是否成功
     */
    public boolean isSuccessful() {
        return winnerId != null && !winnerId.isBlank();
    }
}

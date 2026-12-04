package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 情景记忆 - 历史 Craft 执行片段。
 *
 * <p>记录历史任务执行过程中的关键步骤、结果摘要、成功/失败标志与质量评分，
 * 供未来相似任务在 Observe 阶段召回与回放。</p>
 */
@Data
@TableName("episodic_memory")
public class EpisodicMemory {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 全局唯一片段ID */
    private String episodeId;

    /** 所属用户 */
    private Long userId;

    /** 来源 Craft ID */
    private String craftId;

    /** 任务类型 */
    private String taskType;

    /** 步骤ID */
    private String stepId;

    /** 步骤名称 */
    private String stepName;

    /** Craft 原始目标 */
    private String goal;

    /** 上下文摘要 */
    private String contextSummary;

    /** 结果摘要 */
    private String resultSummary;

    /** 1=成功 0=失败 */
    private Integer success;

    /** 质量评分 */
    private BigDecimal qualityScore;

    /** 使用工具 JSON */
    private String toolsUsed;

    /** 被召回次数 */
    private Integer recalledCount;

    /** 最后被召回时间 */
    private LocalDateTime lastRecalledAt;

    /** 创建时间 */
    private LocalDateTime createTime;
}

package com.simon.agentcraft.craft.planner;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Planner 进化日志实体
 *
 * <p>记录 Planner 每次自适应进化的版本、变更内容、A/B 对比效果，用于追踪规划策略的演进历史。</p>
 */
@Data
@TableName("planner_evolution_log")
public class PlannerEvolutionLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 进化版本号，如 1.0.0 -> 1.1.0 */
    private String version;

    /** 上一版本号 */
    private String previousVersion;

    /** 变更摘要 */
    private String changeSummary;

    /** 变更详细内容（JSON） */
    private String changeDetails;

    /** 进化前成功率 */
    private BigDecimal successRateBefore;

    /** 进化后成功率 */
    private BigDecimal successRateAfter;

    /** 计划生成平均耗时变化（毫秒） */
    private Integer avgPlanTimeDeltaMs;

    /** 触发原因：SCHEDULED / MANUAL / THRESHOLD */
    private String triggerReason;

    /** 状态：APPLIED / ROLLED_BACK / EXPERIMENTAL */
    private String status;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 进化生效时间 */
    private LocalDateTime evolvedAt;
}

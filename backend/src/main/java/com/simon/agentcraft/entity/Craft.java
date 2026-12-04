package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.simon.agentcraft.tenant.TenantTable;

/**
 * Craft 实体：任务工坊记录
 *
 * <p>存储用户发起的每一次 Craft 执行记录，支持事件溯源。</p>
 */
@Data
@TenantTable
@TableName("craft")
public class Craft {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** Craft UUID */
    private String craftId;

    /** 用户 ID */
    private Long userId;

    /** 目标描述 */
    private String goal;

    /** 任务类型 */
    private String taskType;

    /** 执行模式：SIMPLE / COMPLEX / COLLABORATIVE */
    private String executionMode;

    /** 状态：PLANNED / RUNNING / PAUSED / COMPLETED / FAILED / ABORTED */
    private String status;

    /** 最终输出 */
    private String output;

    /** 执行轨迹（JSON） */
    private String trace;

    /** 使用的 Agent 列表（JSON） */
    private String agents;

    /** 使用的工具列表（JSON） */
    private String tools;

    /** Token 消耗 */
    private Integer tokenUsed;

    /** 执行时间（毫秒） */
    private Integer elapsedMs;

    /** 质量评分 */
    private Double qualityScore;

    /** 用户反馈评分 */
    private Integer userRating;

    /** 知识库范围（JSON） */
    private String kbIds;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 完成时间 */
    private LocalDateTime completeTime;
}

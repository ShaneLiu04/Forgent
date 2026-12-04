package com.simon.agentcraft.abtest.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A/B 实验主表实体
 * 对应数据表: ab_experiment
 *
 * <p>设计要点：
 * 1. 实验按类型（prompt/model/rag_param）区分，支持模型、Prompt、RAG 参数三种 A/B 实验。
 * 2. 状态机：draft -> running -> paused/completed，仅 running 状态会参与流量分配。
 * 3. traffic_percent 控制整体进入实验的流量百分比，与 variant 权重共同决定用户命中哪个分组。
 * 4. 时间窗口（start_time/end_time）在运行态校验，到期自动不再分配新流量。
 */
@Data
@TableName("ab_experiment")
public class AbExperiment {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 实验名称 */
    private String name;

    /** 实验类型: prompt / model / rag_param */
    private String type;

    /** 状态: draft / running / paused / completed */
    private String status;

    /** 进入实验的整体流量百分比 (0-100) */
    private Integer trafficPercent;

    /** 实验开始时间 */
    private LocalDateTime startTime;

    /** 实验结束时间 */
    private LocalDateTime endTime;

    /** 创建人用户ID */
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 逻辑删除: 0正常 1删除 */
    @TableLogic
    private Integer deleted;
}

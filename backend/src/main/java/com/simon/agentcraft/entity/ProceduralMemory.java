package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 程序记忆 - 策略模板。
 *
 * <p>存储 Swarm 执行过程中积累的可复用策略模板，如“生成研究报告”的标准步骤、
 * “代码审查”的检查清单等。支持全局、用户级、项目级多作用域。</p>
 */
@Data
@TableName("procedural_memory")
public class ProceduralMemory {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 策略ID */
    private String strategyId;

    /** 策略名称 */
    private String name;

    /** 版本号 */
    private String version;

    /** 适用任务类型 */
    private String taskType;

    /** 作用域：GLOBAL / USER / PROJECT */
    private String scope;

    /** 所属用户，NULL 表示全局 */
    private Long userId;

    /** 策略描述 */
    private String description;

    /** 提示词模板 */
    private String promptTemplate;

    /** 策略参数 JSON */
    private String parameters;

    /** 标签 JSON，用于召回过滤 */
    private String tags;

    /** 成功次数 */
    private Integer successCount;

    /** 失败次数 */
    private Integer failureCount;

    /** 被召回次数 */
    private Integer hitCount;

    /** 平均质量评分 */
    private BigDecimal avgQualityScore;

    /** 状态: ACTIVE/DEPRECATED/EXPERIMENTAL */
    private String status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后使用时间 */
    private LocalDateTime lastUsedAt;

    /** 最后被召回时间 */
    private LocalDateTime lastHitAt;

    /**
     * 获取模板内容（兼容字段名 promptTemplate / template）
     */
    public String getTemplate() {
        return promptTemplate;
    }
}

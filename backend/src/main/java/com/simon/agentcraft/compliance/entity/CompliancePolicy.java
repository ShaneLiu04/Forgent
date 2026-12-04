package com.simon.agentcraft.compliance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 合规策略实体
 * <p>定义系统合规规则，支持多种规则类型。</p>
 */
@Data
@TableName("compliance_policy")
public class CompliancePolicy {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 策略名称
     */
    private String name;

    /**
     * 规则类型
     * <ul>
     *   <li>DATA_RETENTION - 数据保留期限</li>
     *   <li>ACCESS_CONTROL - 访问控制</li>
     *   <li>ENCRYPTION - 加密要求</li>
     *   <li>AUDIT_LOG - 审计日志</li>
     *   <li>CROSS_BORDER - 跨境传输限制</li>
     * </ul>
     */
    private String ruleType;

    /**
     * 规则条件（JSON 或 Rego 表达式）
     */
    private String condition;

    /**
     * 触发动作（如：BLOCK, WARN, ARCHIVE, NOTIFY）
     */
    private String action;

    /**
     * 严重程度：LOW, MEDIUM, HIGH, CRITICAL
     */
    private String severity;

    /**
     * 是否启用
     */
    private Boolean enabled;

    /**
     * 描述说明
     */
    private String description;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    private LocalDateTime updatedAt;

    /**
     * 规则类型枚举
     */
    public enum RuleType {
        DATA_RETENTION,
        ACCESS_CONTROL,
        ENCRYPTION,
        AUDIT_LOG,
        CROSS_BORDER
    }

    /**
     * 严重程度枚举
     */
    public enum Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    /**
     * 动作枚举
     */
    public enum ActionType {
        BLOCK, WARN, ARCHIVE, NOTIFY, ALLOW
    }
}

package com.simon.agentcraft.compliance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 合规报告实体
 * <p>记录每次合规扫描的结果与风险评分。</p>
 */
@Data
@TableName("compliance_report")
public class ComplianceReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 检查日期
     */
    private LocalDate checkDate;

    /**
     * 检查总项数
     */
    private Integer totalItems;

    /**
     * 通过项数
     */
    private Integer passedItems;

    /**
     * 失败项数
     */
    private Integer failedItems;

    /**
     * 风险评分（0.00 - 1.00，越低越安全）
     */
    private BigDecimal riskScore;

    /**
     * 详细检查结果（JSON 格式）
     */
    private String details;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;

    /**
     * 计算合规通过率
     */
    public double getPassRate() {
        if (totalItems == null || totalItems == 0) {
            return 0.0;
        }
        return (double) passedItems / totalItems;
    }

    /**
     * 风险等级
     */
    public String getRiskLevel() {
        if (riskScore == null) {
            return "UNKNOWN";
        }
        double score = riskScore.doubleValue();
        if (score < 0.2) return "LOW";
        if (score < 0.5) return "MEDIUM";
        if (score < 0.8) return "HIGH";
        return "CRITICAL";
    }
}

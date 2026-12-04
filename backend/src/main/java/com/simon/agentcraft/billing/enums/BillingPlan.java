package com.simon.agentcraft.billing.enums;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 计费计划枚举
 * 包含 FREE（免费）、STARTER（入门）、PROFESSIONAL（专业）、ENTERPRISE（企业）四种计划
 */
@Getter
public enum BillingPlan {

    FREE("FREE", "免费版", 0L,
         100000L,   // 每月 Token 限额：10万
         Arrays.asList("rag_query", "chat"),  // 可用功能
         1,         // 座位数
         0.00,      // 价格（CNY/月）
         false),    // 不支持超额

    STARTER("STARTER", "入门版", 1L,
            500000L,   // 每月 Token 限额：50万
            Arrays.asList("rag_query", "chat", "knowledge_upload", "doc_parse", "web_search"),
            3,         // 座位数
            99.00,     // 价格（CNY/月）
            true),     // 支持超额

    PROFESSIONAL("PROFESSIONAL", "专业版", 2L,
                 2000000L,  // 每月 Token 限额：200万
                 Arrays.asList("rag_query", "chat", "knowledge_upload", "doc_parse", "web_search", "craft", "memory"),
                 10,        // 座位数
                 399.00,    // 价格（CNY/月）
                 true),

    ENTERPRISE("ENTERPRISE", "企业版", 3L,
               10000000L, // 每月 Token 限额：1000万
               Arrays.asList("rag_query", "chat", "knowledge_upload", "doc_parse", "web_search", "craft", "memory", "api_access", "custom_model"),
               50,        // 座位数
               1999.00,   // 价格（CNY/月）
               true);

    /** 计划编码 */
    private final String code;

    /** 计划名称 */
    private final String name;

    /** 计划等级（用于排序） */
    private final Long level;

    /** 每月 Token 限额 */
    private final Long tokenQuota;

    /** 可用功能列表 */
    private final List<String> features;

    /** 座位数 */
    private final Integer seatCount;

    /** 月度价格（CNY） */
    private final Double price;

    /** 是否支持超额计费 */
    private final boolean overageEnabled;

    BillingPlan(String code, String name, Long level,
                Long tokenQuota, List<String> features,
                Integer seatCount, Double price, boolean overageEnabled) {
        this.code = code;
        this.name = name;
        this.level = level;
        this.tokenQuota = tokenQuota;
        this.features = features;
        this.seatCount = seatCount;
        this.price = price;
        this.overageEnabled = overageEnabled;
    }

    /**
     * 根据编码获取计划
     */
    public static BillingPlan fromCode(String code) {
        for (BillingPlan plan : values()) {
            if (plan.getCode().equalsIgnoreCase(code)) {
                return plan;
            }
        }
        return FREE;
    }

    /**
     * 检查功能是否在当前计划中可用
     */
    public boolean supportsFeature(String featureCode) {
        return features.contains(featureCode);
    }
}

package com.simon.agentcraft.billing;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 计费系统配置属性
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "agentcraft.billing")
public class BillingConfig {

    /** 是否启用计费系统 */
    private boolean enabled = false;

    /** 默认货币 */
    private String defaultCurrency = "CNY";

    /** 模型单价配置（每千 Token，单位：默认货币） */
    private Map<String, ModelPrice> modelPrices = new HashMap<>();

    /** 功能单价配置（每次调用，单位：默认货币） */
    private Map<String, Double> featurePrices = new HashMap<>();

    /** 超额单价倍数（相对于基础单价） */
    private double overageMultiplier = 2.0;

    /** 超额告警阈值（百分比） */
    private double quotaAlertThreshold = 0.85;

    /** 超额处理策略：BLOCK/WARN/ALLOW_OVERAGE */
    private String overageStrategy = "WARN";

    @Getter
    @Setter
    public static class ModelPrice {
        private double inputPrice;  // 每千 input token 价格
        private double outputPrice; // 每千 output token 价格
    }
}

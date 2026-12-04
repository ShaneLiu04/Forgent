package com.simon.agentcraft.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * LLM 模型成本定价配置属性
 * 对应 application.yml 中的 llm.cost 节点
 */
@Data
@ConfigurationProperties(prefix = "llm.cost")
public class LlmCostProperties {

    /**
     * 模型定价配置，key 为模型名称
     */
    private Map<String, ModelPrice> models = new HashMap<>();

    /**
     * 货币单位，默认 CNY
     */
    private String currency = "CNY";

    /**
     * 月度预算预警阈值（0.0-1.0），默认 0.80
     */
    private BigDecimal alertThreshold = new BigDecimal("0.80");

    /**
     * 单个模型的定价
     */
    @Data
    public static class ModelPrice {
        /**
         * 输入价格（每千 Token）
         */
        private BigDecimal inputPrice = BigDecimal.ZERO;
        /**
         * 输出价格（每千 Token）
         */
        private BigDecimal outputPrice = BigDecimal.ZERO;
    }
}

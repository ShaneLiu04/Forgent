package com.simon.agentcraft.billing.service;

import com.simon.agentcraft.billing.BillingConfig;
import com.simon.agentcraft.billing.entity.BillingEvent;
import com.simon.agentcraft.billing.entity.Subscription;
import com.simon.agentcraft.billing.enums.BillingPlan;
import com.simon.agentcraft.billing.mapper.BillingEventMapper;
import com.simon.agentcraft.billing.mapper.SubscriptionMapper;
import com.simon.agentcraft.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 计费引擎核心服务
 * 按 Token / 按功能 / 按座位 计费
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillingService {

    private final BillingConfig billingConfig;
    private final SubscriptionMapper subscriptionMapper;
    private final BillingEventMapper billingEventMapper;
    private final QuotaService quotaService;

    /**
     * 按 Token 计费
     *
     * @param userId       用户ID
     * @param tenantId     租户ID
     * @param inputTokens  输入 Token 数
     * @param outputTokens 输出 Token 数
     * @param model        模型名称
     * @return 计费事件
     */
    @Transactional(rollbackFor = Exception.class)
    public BillingEvent chargeToken(String userId, String tenantId, long inputTokens, long outputTokens, String model) {
        if (!billingConfig.isEnabled()) {
            return null;
        }
        Long uid = Long.valueOf(userId);
        String tid = (tenantId != null) ? tenantId : TenantContext.getCurrentTenantId();

        // 计算费用
        BigDecimal cost = calculateTokenCost(inputTokens, outputTokens, model);

        // 检查配额
        boolean quotaExceeded = quotaService.checkQuota(uid, tid);
        if (quotaExceeded) {
            log.warn("[计费引擎] 用户 {} 配额已超限，Token 计费标记为超额", uid);
            cost = cost.multiply(BigDecimal.valueOf(billingConfig.getOverageMultiplier()));
        }

        // 创建计费事件
        BillingEvent event = new BillingEvent();
        event.setTenantId(tid);
        event.setUserId(uid);
        event.setEventType("TOKEN_CHARGE");
        event.setResourceType("llm");
        event.setResourceId(model);
        event.setAmount(inputTokens + outputTokens);
        event.setCost(cost);
        event.setCurrency(billingConfig.getDefaultCurrency());
        event.setStatus(quotaExceeded && "BLOCK".equals(billingConfig.getOverageStrategy()) ? "FAILED" : "SUCCESS");
        billingEventMapper.insert(event);

        // 增加使用量
        if ("SUCCESS".equals(event.getStatus())) {
            quotaService.incrementUsage(uid, "token", inputTokens + outputTokens);
        }

        log.info("[计费引擎] Token 计费: user={}, model={}, tokens={}, cost={}", uid, model, inputTokens + outputTokens, cost);
        return event;
    }

    /**
     * 按功能计费
     *
     * @param userId      用户ID
     * @param tenantId    租户ID
     * @param featureCode 功能编码（如 rag_query, knowledge_upload, doc_parse 等）
     * @return 计费事件
     */
    @Transactional(rollbackFor = Exception.class)
    public BillingEvent chargeFeature(String userId, String tenantId, String featureCode) {
        if (!billingConfig.isEnabled()) {
            return null;
        }
        Long uid = Long.valueOf(userId);
        String tid = (tenantId != null) ? tenantId : TenantContext.getCurrentTenantId();

        // 获取功能单价
        BigDecimal unitPrice = getFeaturePrice(featureCode);

        // 检查配额
        boolean quotaExceeded = quotaService.checkQuota(uid, tid);
        BillingEvent event = new BillingEvent();
        event.setTenantId(tid);
        event.setUserId(uid);
        event.setEventType("FEATURE_CHARGE");
        event.setResourceType(featureCode);
        event.setAmount(1L);
        event.setCost(unitPrice);
        event.setCurrency(billingConfig.getDefaultCurrency());
        event.setStatus(quotaExceeded && "BLOCK".equals(billingConfig.getOverageStrategy()) ? "FAILED" : "SUCCESS");
        billingEventMapper.insert(event);

        if ("SUCCESS".equals(event.getStatus())) {
            quotaService.incrementUsage(uid, featureCode, 1);
        }

        log.info("[计费引擎] 功能计费: user={}, feature={}, cost={}", uid, featureCode, unitPrice);
        return event;
    }

    /**
     * 检查配额是否超限
     *
     * @param userId   用户ID
     * @param tenantId 租户ID
     * @return true 表示已超限
     */
    public boolean checkQuota(String userId, String tenantId) {
        if (!billingConfig.isEnabled()) {
            return false;
        }
        Long uid = Long.valueOf(userId);
        String tid = (tenantId != null) ? tenantId : TenantContext.getCurrentTenantId();
        return quotaService.checkQuota(uid, tid);
    }

    /**
     * 生成使用报告
     *
     * @param tenantId  租户ID
     * @param startDate 开始日期
     * @param endDate   结束日期
     * @return 使用报告（费用汇总）
     */
    public BillingReport getUsageReport(String tenantId, LocalDate startDate, LocalDate endDate) {
        if (!billingConfig.isEnabled()) {
            return BillingReport.empty();
        }
        LocalDateTime start = LocalDateTime.of(startDate, LocalTime.MIN);
        LocalDateTime end = LocalDateTime.of(endDate, LocalTime.MAX);

        BigDecimal totalCost = billingEventMapper.sumCostByTenantIdAndDateRange(tenantId, start, end);
        Long totalTokens = billingEventMapper.sumTodayTokensByUserId(0L); // 需要扩展为按租户统计

        BillingReport report = new BillingReport();
        report.setTenantId(tenantId);
        report.setStartDate(startDate);
        report.setEndDate(endDate);
        report.setTotalCost(totalCost);
        report.setCurrency(billingConfig.getDefaultCurrency());

        log.info("[计费引擎] 生成使用报告: tenant={}, totalCost={}", tenantId, totalCost);
        return report;
    }

    // ==================== 私有方法 ====================

    /**
     * 计算 Token 费用
     */
    private BigDecimal calculateTokenCost(long inputTokens, long outputTokens, String model) {
        BillingConfig.ModelPrice price = billingConfig.getModelPrices().get(model);
        if (price == null) {
            // 默认使用 qwen-plus 价格
            price = billingConfig.getModelPrices().getOrDefault("qwen-plus",
                    new BillingConfig.ModelPrice() {{ setInputPrice(0.0005); setOutputPrice(0.0015); }});
        }
        BigDecimal inputCost = BigDecimal.valueOf(inputTokens)
                .multiply(BigDecimal.valueOf(price.getInputPrice()))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        BigDecimal outputCost = BigDecimal.valueOf(outputTokens)
                .multiply(BigDecimal.valueOf(price.getOutputPrice()))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        return inputCost.add(outputCost);
    }

    /**
     * 获取功能单价
     */
    private BigDecimal getFeaturePrice(String featureCode) {
        Double price = billingConfig.getFeaturePrices().get(featureCode);
        if (price == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(price);
    }

    // ==================== 内部报告类 ====================

    @lombok.Data
    public static class BillingReport {
        private String tenantId;
        private LocalDate startDate;
        private LocalDate endDate;
        private BigDecimal totalCost;
        private String currency;
        private Long totalTokens;
        private Long totalEvents;

        public static BillingReport empty() {
            BillingReport report = new BillingReport();
            report.setTotalCost(BigDecimal.ZERO);
            report.setCurrency("CNY");
            return report;
        }
    }
}

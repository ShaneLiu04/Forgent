package com.simon.agentcraft.billing.controller;

import com.simon.agentcraft.billing.enums.BillingPlan;
import com.simon.agentcraft.billing.entity.BillingEvent;
import com.simon.agentcraft.billing.entity.Subscription;
import com.simon.agentcraft.billing.service.BillingService;
import com.simon.agentcraft.billing.mapper.BillingEventMapper;
import com.simon.agentcraft.billing.mapper.SubscriptionMapper;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

/**
 * 计费管理 API（管理员端）
 * 提供计费计划、订阅、使用统计、报告等管理接口
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/billing")
@RequiredArgsConstructor
@PreAuthorize("hasRole('admin')")
public class BillingController {

    private final BillingService billingService;
    private final SubscriptionMapper subscriptionMapper;
    private final BillingEventMapper billingEventMapper;

    /**
     * 获取计费计划列表
     */
    @GetMapping("/plans")
    public Result<List<BillingPlan>> listPlans() {
        log.info("[计费管理] 获取计费计划列表");
        return Result.success(Arrays.asList(BillingPlan.values()));
    }

    /**
     * 获取订阅列表（支持按租户过滤）
     */
    @GetMapping("/subscriptions")
    public Result<List<Subscription>> listSubscriptions(
            @RequestParam(required = false) String tenantId) {
        String currentTenantId = TenantContext.getCurrentTenantId();
        String queryTenantId = (tenantId != null && !tenantId.isBlank()) ? tenantId : currentTenantId;
        log.info("[计费管理] 查询订阅列表, tenantId={}", queryTenantId);
        List<Subscription> list = subscriptionMapper.selectByTenantId(queryTenantId);
        return Result.success(list);
    }

    /**
     * 创建订阅
     */
    @PostMapping("/subscriptions")
    public Result<Long> createSubscription(@RequestBody Subscription subscription) {
        log.info("[计费管理] 创建订阅: user={}, plan={}", subscription.getUserId(), subscription.getPlan());
        BillingPlan plan = BillingPlan.fromCode(subscription.getPlan());
        subscription.setTokenQuota(plan.getTokenQuota());
        subscription.setSeatCount(plan.getSeatCount());
        subscription.setPrice(java.math.BigDecimal.valueOf(plan.getPrice()));
        subscription.setStatus("ACTIVE");
        subscription.setUsedTokens(0L);
        subscriptionMapper.insert(subscription);
        return Result.success(subscription.getId());
    }

    /**
     * 获取使用统计
     */
    @GetMapping("/usage")
    public Result<BillingService.BillingReport> getUsage(
            @RequestParam String tenantId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        log.info("[计费管理] 获取使用统计: tenant={}, start={}, end={}", tenantId, startDate, endDate);
        BillingService.BillingReport report = billingService.getUsageReport(tenantId, startDate, endDate);
        return Result.success(report);
    }

    /**
     * 获取计费报告（详细费用明细）
     */
    @GetMapping("/reports")
    public Result<List<BillingEvent>> getBillingReports(
            @RequestParam String tenantId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        log.info("[计费管理] 获取计费报告: tenant={}, start={}, end={}", tenantId, startDate, endDate);
        LocalDateTime start = LocalDateTime.of(startDate, LocalTime.MIN);
        LocalDateTime end = LocalDateTime.of(endDate, LocalTime.MAX);
        List<BillingEvent> events = billingEventMapper.selectByTenantIdAndDateRange(tenantId, start, end);
        return Result.success(events);
    }
}

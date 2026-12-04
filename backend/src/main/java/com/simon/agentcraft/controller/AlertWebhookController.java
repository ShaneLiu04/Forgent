package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.dto.AlertmanagerWebhookDTO;
import com.simon.agentcraft.service.AlertNotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Alertmanager webhook 接收端点。
 *
 * <p>该端点位于 {@code /api/internal/alerts/webhook}，被 Spring Security 放行，
 * 专供内部监控组件调用。生产环境建议通过反向代理或网络策略限制来源 IP。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/internal/alerts")
@RequiredArgsConstructor
public class AlertWebhookController {

    private final AlertNotificationService alertNotificationService;

    /**
     * 接收 Alertmanager webhook 推送。
     */
    @PostMapping("/webhook")
    public Result<Integer> receiveWebhook(@Valid @RequestBody AlertmanagerWebhookDTO payload) {
        int processed = alertNotificationService.handleWebhook(payload);
        log.info("[AlertWebhook] 接收 Alertmanager 推送，处理告警 {} 条", processed);
        return Result.success(processed);
    }
}

package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.vo.AlertEventVO;
import com.simon.agentcraft.service.AlertNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;

/**
 * 告警管理后台接口。
 */
@RestController
@RequestMapping("/api/admin/alerts")
@RequiredArgsConstructor
@Validated
public class AlertAdminController {

    private final AlertNotificationService alertNotificationService;

    /**
     * 获取最近接收的告警事件。
     *
     * @param limit 返回条数，默认 20，最大 100
     */
    @GetMapping("/recent")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<AlertEventVO>> recent(
            @RequestParam(value = "limit", defaultValue = "20") @Min(1) @Max(100) int limit) {
        return Result.success(alertNotificationService.recentEvents(limit));
    }

    /**
     * 管理员确认告警，按指纹移除内存中的告警记录。
     */
    @PostMapping("/{fingerprint}/acknowledge")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> acknowledge(@PathVariable String fingerprint) {
        alertNotificationService.acknowledge(fingerprint);
        return Result.success();
    }
}

package com.simon.agentcraft.compliance;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.compliance.entity.CompliancePolicy;
import com.simon.agentcraft.compliance.entity.ComplianceReport;
import com.simon.agentcraft.compliance.mapper.ComplianceReportMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 合规管理 API（管理员接口）
 * <p>提供合规状态查询、报告查看、手动扫描触发等功能。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/compliance")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ComplianceController {

    private final ComplianceChecker complianceChecker;
    private final ComplianceReportMapper complianceReportMapper;
    private final OpaPolicyEngine opaPolicyEngine;

    /**
     * 获取当前合规状态概览
     * GET /api/admin/compliance/status
     */
    @GetMapping("/status")
    public Result<Map<String, Object>> getStatus() {
        log.info("[ComplianceController] 查询合规状态");
        // 查询最新报告
        List<ComplianceReport> recent = complianceReportMapper.selectRecent(1);
        ComplianceReport latest = recent.isEmpty() ? null : recent.get(0);

        Map<String, Object> status = new HashMap<>();
        status.put("enabled", complianceChecker != null); // 实际应读取配置
        status.put("latestReport", latest);
        if (latest != null) {
            status.put("passRate", latest.getPassRate());
            status.put("riskLevel", latest.getRiskLevel());
        }
        return Result.success(status);
    }

    /**
     * 获取合规报告列表
     * GET /api/admin/compliance/reports?limit=10
     */
    @GetMapping("/reports")
    public Result<List<ComplianceReport>> getReports(
            @RequestParam(value = "limit", defaultValue = "10") int limit) {
        log.info("[ComplianceController] 查询合规报告列表, limit={}", limit);
        List<ComplianceReport> reports = complianceReportMapper.selectRecent(limit);
        return Result.success(reports);
    }

    /**
     * 手动触发合规扫描
     * POST /api/admin/compliance/scan
     */
    @PostMapping("/scan")
    public Result<ComplianceReport> triggerScan() {
        log.info("[ComplianceController] 手动触发合规扫描");
        ComplianceReport report = complianceChecker.scanAll();
        return Result.success(report);
    }

    /**
     * 获取合规策略列表
     * GET /api/admin/compliance/policies
     */
    @GetMapping("/policies")
    public Result<List<Map<String, Object>>> getPolicies() {
        log.info("[ComplianceController] 查询合规策略列表");
        // 返回内置策略说明（实际应从数据库或 OPA 加载）
        List<Map<String, Object>> policies = List.of(
                createPolicyMap("DATA_RETENTION", "数据保留期限", "数据保留超过 3 年必须归档", "HIGH", "ARCHIVE"),
                createPolicyMap("ACCESS_CONTROL", "访问控制", "禁止未授权用户访问绝密文档", "CRITICAL", "BLOCK"),
                createPolicyMap("ENCRYPTION", "加密要求", "敏感数据必须加密存储", "HIGH", "WARN"),
                createPolicyMap("AUDIT_LOG", "审计日志", "所有操作必须记录审计日志", "MEDIUM", "WARN"),
                createPolicyMap("CROSS_BORDER", "跨境传输限制", "禁止机密数据跨境传输", "CRITICAL", "BLOCK")
        );
        return Result.success(policies);
    }

    private Map<String, Object> createPolicyMap(String type, String name, String desc, String severity, String action) {
        Map<String, Object> map = new HashMap<>();
        map.put("ruleType", type);
        map.put("name", name);
        map.put("description", desc);
        map.put("severity", severity);
        map.put("action", action);
        map.put("enabled", true);
        return map;
    }
}

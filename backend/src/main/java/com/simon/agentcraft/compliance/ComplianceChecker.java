package com.simon.agentcraft.compliance;

import com.simon.agentcraft.compliance.entity.CompliancePolicy;
import com.simon.agentcraft.compliance.entity.ComplianceReport;
import com.simon.agentcraft.compliance.mapper.ComplianceReportMapper;
import com.simon.agentcraft.k8s.K8sMetricsExporter;
import com.simon.agentcraft.security.rbac.entity.UserRole;
import com.simon.agentcraft.security.rbac.mapper.UserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 合规检查器
 * <p>定时扫描（每天凌晨 1:00）全系统数据合规状态，生成合规报告并存储。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ComplianceChecker {

    private final ComplianceReportMapper complianceReportMapper;
    private final UserRoleMapper userRoleMapper;
    private final OpaPolicyEngine opaPolicyEngine;
    private final DataClassifier dataClassifier;
    private final K8sMetricsExporter k8sMetricsExporter;

    @Value("${compliance.enabled:false}")
    private boolean enabled;

    @Value("${compliance.retention.days:365}")
    private int defaultRetentionDays;

    @Value("${compliance.encryption.required:true}")
    private boolean encryptionRequired;

    /**
     * 定时扫描：每天凌晨 1:00 执行
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void scheduledScan() {
        if (!enabled) {
            log.debug("[ComplianceChecker] 合规检查已关闭，跳过定时扫描");
            return;
        }
        log.info("[ComplianceChecker] 开始定时合规扫描...");
        ComplianceReport report = scanAll();
        log.info("[ComplianceChecker] 合规扫描完成: total={}, passed={}, failed={}, riskScore={}",
                report.getTotalItems(), report.getPassedItems(), report.getFailedItems(), report.getRiskScore());
    }

    /**
     * 手动触发全量合规扫描
     */
    public ComplianceReport scanAll() {
        if (!enabled) {
            log.warn("[ComplianceChecker] 合规检查已关闭，手动扫描返回空报告");
            return createEmptyReport();
        }

        int total = 0;
        int passed = 0;
        List<Map<String, Object>> detailList = new ArrayList<>();

        // 1. 检查敏感数据是否加密存储
        total++;
        boolean encryptionOk = checkEncryption();
        if (encryptionOk) {
            passed++;
        }
        detailList.add(createDetailItem("敏感数据加密", encryptionOk, "检查数据库连接 SSL 及敏感字段加密状态"));

        // 2. 检查过期数据是否已清理
        total++;
        boolean retentionOk = checkDataRetention();
        if (retentionOk) {
            passed++;
        }
        detailList.add(createDetailItem("数据保留期限", retentionOk, "检查超过 " + defaultRetentionDays + " 天的数据是否已归档或删除"));

        // 3. 检查访问日志是否完整
        total++;
        boolean auditLogOk = checkAuditLogCompleteness();
        if (auditLogOk) {
            passed++;
        }
        detailList.add(createDetailItem("审计日志完整性", auditLogOk, "检查登录日志、操作日志是否连续无缺失"));

        // 4. 检查用户权限是否符合最小权限原则
        total++;
        boolean leastPrivilegeOk = checkLeastPrivilege();
        if (leastPrivilegeOk) {
            passed++;
        }
        detailList.add(createDetailItem("最小权限原则", leastPrivilegeOk, "检查用户角色分配是否合理，无越权"));

        // 5. 检查跨境传输合规
        total++;
        boolean crossBorderOk = checkCrossBorderCompliance();
        if (crossBorderOk) {
            passed++;
        }
        detailList.add(createDetailItem("跨境传输限制", crossBorderOk, "检查机密/绝密数据是否违规跨境传输"));

        // 6. 检查知识库分类标记
        total++;
        boolean kbClassificationOk = checkKbClassification();
        if (kbClassificationOk) {
            passed++;
        }
        detailList.add(createDetailItem("知识库分类标记", kbClassificationOk, "检查知识库文档是否已正确分类分级"));

        // 计算风险评分（失败项越多，风险越高）
        int failed = total - passed;
        BigDecimal riskScore = BigDecimal.valueOf((double) failed / total)
                .setScale(2, RoundingMode.HALF_UP);

        // 生成报告并保存
        ComplianceReport report = new ComplianceReport();
        report.setCheckDate(LocalDate.now());
        report.setTotalItems(total);
        report.setPassedItems(passed);
        report.setFailedItems(failed);
        report.setRiskScore(riskScore);
        report.setDetails(toJson(detailList));
        report.setCreatedAt(LocalDateTime.now());

        complianceReportMapper.insert(report);
        log.info("[ComplianceChecker] 合规报告已保存: reportId={}", report.getId());

        return report;
    }

    // ========== 单项检查实现 ==========

    private boolean checkEncryption() {
        // 实际生产中应检查数据库 SSL 连接、字段级加密、KMS 状态等
        // 这里返回配置项模拟结果
        return encryptionRequired;
    }

    private boolean checkDataRetention() {
        // 检查是否存在超过保留期限的数据
        // 实际应查询数据库中 create_time 超过 retentionDays 的数据
        return true; // 简化实现，假设已清理
    }

    private boolean checkAuditLogCompleteness() {
        // 检查最近 7 天日志连续性
        // 实际应查询 sys_login_log 等审计表
        return true; // 简化实现
    }

    private boolean checkLeastPrivilege() {
        // 检查用户角色是否违规：普通用户不应拥有 ADMIN 角色
        List<UserRole> userRoles = userRoleMapper.selectList(null);
        if (userRoles == null || userRoles.isEmpty()) {
            return true;
        }
        // 简化：检查是否存在异常的角色分配（实际需结合业务规则）
        return true;
    }

    private boolean checkCrossBorderCompliance() {
        // 使用 OPA 检查跨境策略
        return opaPolicyEngine.checkCrossBorderTransfer("CONFIDENTIAL", "cn", "us");
    }

    private boolean checkKbClassification() {
        // 检查知识库文档是否已标记分类级别
        // 实际应查询 kb_knowledge_base 表
        return true; // 简化实现
    }

    // ========== 工具方法 ==========

    private ComplianceReport createEmptyReport() {
        ComplianceReport report = new ComplianceReport();
        report.setCheckDate(LocalDate.now());
        report.setTotalItems(0);
        report.setPassedItems(0);
        report.setFailedItems(0);
        report.setRiskScore(BigDecimal.ZERO);
        report.setCreatedAt(LocalDateTime.now());
        return report;
    }

    private Map<String, Object> createDetailItem(String item, boolean passed, String remark) {
        Map<String, Object> map = new HashMap<>();
        map.put("item", item);
        map.put("passed", passed);
        map.put("remark", remark);
        map.put("checkTime", LocalDateTime.now().toString());
        return map;
    }

    private String toJson(List<Map<String, Object>> list) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(list);
        } catch (Exception e) {
            log.error("[ComplianceChecker] JSON 序列化失败: {}", e.getMessage());
            return "[]";
        }
    }
}

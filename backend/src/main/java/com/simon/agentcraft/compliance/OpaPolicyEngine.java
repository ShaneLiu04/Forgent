package com.simon.agentcraft.compliance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simon.agentcraft.safety.GuardRailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * OPA（Open Policy Agent）策略引擎
 * <p>通过 RestTemplate 调用 OPA 服务（opa:8181/v1/data），执行 Rego 策略评估。</p>
 * <p>与 {@link GuardRailService} 集成：安全审查前通过 OPA 检查。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpaPolicyEngine {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final GuardRailService guardRailService;

    @Value("${compliance.opa.url:${opa.url:http://opa:8181}}")
    private String opaUrl;

    @Value("${compliance.opa.enabled:${opa.enabled:false}}")
    private boolean enabled;

    /**
     * 评估 OPA 策略
     *
     * @param policyPath OPA 策略路径（如：/v1/data/agentcraft/data_access）
     * @param input      输入数据（会被序列化为 JSON）
     * @return 评估结果：true=允许，false=拒绝
     */
    public boolean evaluate(String policyPath, Map<String, Object> input) {
        if (!enabled) {
            log.debug("[OpaPolicyEngine] OPA 已关闭，默认允许");
            return true;
        }

        String url = opaUrl + policyPath;
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("input", input);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            if (response.getBody() == null) {
                log.warn("[OpaPolicyEngine] OPA 返回空响应: path={}", policyPath);
                return false;
            }

            // 解析 OPA 标准响应格式：{ "result": { "allow": true } }
            Map<String, Object> result = (Map<String, Object>) response.getBody().get("result");
            if (result == null) {
                log.warn("[OpaPolicyEngine] OPA 返回结果为空: path={}", policyPath);
                return false;
            }

            Boolean allow = (Boolean) result.get("allow");
            if (allow == null) {
                allow = Boolean.FALSE;
            }

            log.info("[OpaPolicyEngine] OPA 策略评估: path={}, allow={}, inputKeys={}",
                    policyPath, allow, input.keySet());
            return allow;

        } catch (Exception e) {
            log.error("[OpaPolicyEngine] OPA 策略评估异常: path={}, err={}", policyPath, e.getMessage());
            // 异常时默认拒绝（安全优先）
            return false;
        }
    }

    /**
     * 检查数据访问权限（与 GuardRailService 集成）
     *
     * @param userId     用户 ID
     * @param dataLevel  数据分类级别（TOP_SECRET / CONFIDENTIAL / INTERNAL / PUBLIC）
     * @param action     操作类型（READ / WRITE / DELETE / EXPORT）
     * @param dataRegion 数据所在地区（cn / us / eu）
     * @return 是否允许访问
     */
    public boolean checkDataAccess(Long userId, String dataLevel, String action, String dataRegion) {
        Map<String, Object> input = new HashMap<>();
        input.put("user_id", userId);
        input.put("data_level", dataLevel);
        input.put("action", action);
        input.put("data_region", dataRegion);
        input.put("timestamp", System.currentTimeMillis());

        boolean allowed = evaluate("/v1/data/agentcraft/data_access", input);
        if (!allowed) {
            log.warn("[OpaPolicyEngine] OPA 拒绝数据访问: userId={}, dataLevel={}, action={}",
                    userId, dataLevel, action);
        }
        return allowed;
    }

    /**
     * 检查跨境传输合规性
     *
     * @param dataLevel    数据分类级别
     * @param sourceRegion 来源地区
     * @param targetRegion 目标地区
     * @return 是否允许传输
     */
    public boolean checkCrossBorderTransfer(String dataLevel, String sourceRegion, String targetRegion) {
        Map<String, Object> input = new HashMap<>();
        input.put("data_level", dataLevel);
        input.put("source_region", sourceRegion);
        input.put("target_region", targetRegion);

        return evaluate("/v1/data/agentcraft/cross_border", input);
    }

    /**
     * 检查数据保留期限
     *
     * @param dataType     数据类型
     * @param createTime   创建时间戳
     * @param retentionDays 保留天数
     * @return 是否已过期
     */
    public boolean checkDataRetention(String dataType, long createTime, int retentionDays) {
        Map<String, Object> input = new HashMap<>();
        input.put("data_type", dataType);
        input.put("create_time", createTime);
        input.put("retention_days", retentionDays);
        input.put("now", System.currentTimeMillis());

        return evaluate("/v1/data/agentcraft/data_retention", input);
    }
}

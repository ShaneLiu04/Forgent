package com.simon.agentcraft.watermark;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.watermark.config.WatermarkProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * C2PA 内容凭证服务 - 为 AI 生成内容添加数字签名和溯源信息
 * 记录内容生成信息：模型、时间、用户、租户
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class C2paService {

    private final WatermarkProperties watermarkProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    private static final String C2PA_VERSION = "0.2";

    /**
     * 为内容添加 C2PA 签名
     */
    public Map<String, Object> signContent(byte[] content, String contentType, Map<String, Object> metadata) {
        if (!watermarkProperties.getC2pa().isEnabled()) {
            log.warn("C2PA 功能未启用，跳过签名");
            return buildUnsignedResult(content, contentType);
        }
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("内容不能为空");
        }

        try {
            String base64Content = Base64.getEncoder().encodeToString(content);
            String url = watermarkProperties.getC2pa().getPythonServiceUrl() + "/api/c2pa/sign";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = new HashMap<>();
            body.put("content", base64Content);
            body.put("content_type", contentType);
            body.put("c2pa_version", C2PA_VERSION);
            body.put("metadata", metadata);
            body.put("cert_path", watermarkProperties.getC2pa().getCertPath());
            body.put("cert_password", watermarkProperties.getC2pa().getCertPassword());

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> result = response.getBody();
                String signedBase64 = (String) result.get("signed_content");
                byte[] signedContent = Base64.getDecoder().decode(signedBase64);

                Map<String, Object> signedResult = new HashMap<>();
                signedResult.put("content", signedContent);
                signedResult.put("contentType", contentType);
                signedResult.put("signed", true);
                signedResult.put("c2paVersion", C2PA_VERSION);
                signedResult.put("signatureTimestamp", result.get("signature_timestamp"));
                signedResult.put("manifest", result.get("manifest"));

                log.info("C2PA 签名完成: contentType={}, size={}, model={}",
                        contentType, content.length, metadata.get("model"));
                return signedResult;
            }
            log.error("C2PA 签名失败: status={}", response.getStatusCode());
            return buildUnsignedResult(content, contentType);
        } catch (Exception e) {
            log.error("C2PA 签名异常", e);
            return buildUnsignedResult(content, contentType); // 失败返回未签名内容，保证可用性
        }
    }

    /**
     * 验证 C2PA 签名内容
     */
    public Map<String, Object> verifyContent(byte[] content) {
        if (content == null || content.length == 0) {
            return Map.of("valid", false, "error", "内容为空");
        }

        try {
            String base64Content = Base64.getEncoder().encodeToString(content);
            String url = watermarkProperties.getC2pa().getPythonServiceUrl() + "/api/c2pa/verify";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of(
                    "content", base64Content,
                    "c2pa_version", C2PA_VERSION
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> result = response.getBody();
                boolean valid = Boolean.TRUE.equals(result.get("valid"));
                log.info("C2PA 验证结果: valid={}, model={}", valid, result.get("model"));
                return Map.of(
                        "valid", valid,
                        "model", result.get("model"),
                        "generationTime", result.get("generation_time"),
                        "userId", result.get("user_id"),
                        "tenantId", result.get("tenant_id"),
                        "manifest", result.get("manifest"),
                        "details", result.get("details")
                );
            }
            log.error("C2PA 验证失败: status={}", response.getStatusCode());
            return Map.of("valid", false, "error", "验证服务返回错误");
        } catch (Exception e) {
            log.error("C2PA 验证异常", e);
            return Map.of("valid", false, "error", e.getMessage());
        }
    }

    /**
     * 构建未签名结果（降级处理）
     */
    private Map<String, Object> buildUnsignedResult(byte[] content, String contentType) {
        Map<String, Object> result = new HashMap<>();
        result.put("content", content);
        result.put("contentType", contentType);
        result.put("signed", false);
        result.put("c2paVersion", null);
        return result;
    }

    /**
     * 构建 C2PA 元数据
     */
    public Map<String, Object> buildMetadata(String model, String userId, String tenantId, Map<String, Object> generationParams) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("model", model);
        metadata.put("userId", userId);
        metadata.put("tenantId", tenantId);
        metadata.put("generationTime", java.time.LocalDateTime.now().toString());
        metadata.put("generationParams", generationParams != null ? generationParams : new HashMap<>());
        metadata.put("application", "AgentCraft-Claw");
        metadata.put("c2paVersion", C2PA_VERSION);
        return metadata;
    }
}

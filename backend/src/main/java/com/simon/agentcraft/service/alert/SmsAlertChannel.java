package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 短信网关告警通道。
 *
 * <p>采用通用 HTTP Webhook 格式，适配多数国内短信平台：</p>
 * <pre>
 * {
 *   "apiKey": "...",
 *   "templateCode": "...",
 *   "toList": ["13800138000"],
 *   "params": {"content": "短信内容"}
 * }
 * </pre>
 * <p>如贵司短信平台字段不同，可继承此类或修改 {@link #buildPayload(AlertEventVO)}。</p>
 */
@Slf4j
@Component
public class SmsAlertChannel implements AlertChannel {

    private final RestTemplate restTemplate;
    private final AlertChannelProperties.Sms properties;

    public SmsAlertChannel(@Qualifier("alertRestTemplate") RestTemplate restTemplate, AlertChannelProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties.getSms();
    }

    @Override
    public String getName() {
        return "sms";
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getWebhookUrl())
                && properties.getToList() != null
                && !properties.getToList().isEmpty();
    }

    protected Map<String, Object> buildPayload(AlertEventVO event) {
        Map<String, Object> params = new HashMap<>();
        params.put("content", AlertMessageFormatter.smsText(event));
        params.put("alertName", event.getAlertName());
        params.put("severity", event.getSeverity());
        params.put("status", event.getStatus());

        Map<String, Object> payload = new HashMap<>();
        payload.put("apiKey", properties.getApiKey());
        payload.put("templateCode", properties.getTemplateCode());
        payload.put("toList", properties.getToList());
        payload.put("params", params);
        return payload;
    }

    @Override
    public void send(AlertEventVO event) {
        if (!isEnabled()) {
            log.debug("[AlertChannel] {} 未启用，跳过发送", getName());
            return;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(buildPayload(event), headers);
            restTemplate.postForEntity(properties.getWebhookUrl(), request, String.class);
            log.info("[AlertChannel] {} 告警发送成功: alertName={}", getName(), event.getAlertName());
        } catch (Exception e) {
            log.error("[AlertChannel] {} 告警发送失败: alertName={}", getName(), event.getAlertName(), e);
        }
    }
}

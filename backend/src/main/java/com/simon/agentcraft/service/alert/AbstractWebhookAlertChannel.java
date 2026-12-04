package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Webhook 告警通道抽象基类。
 */
@Slf4j
public abstract class AbstractWebhookAlertChannel implements AlertChannel {

    private final RestTemplate restTemplate;
    private final AlertChannelProperties.Webhook properties;

    protected AbstractWebhookAlertChannel(RestTemplate restTemplate, AlertChannelProperties.Webhook properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled() && properties.getUrl() != null && !properties.getUrl().isBlank();
    }

    protected String getUrl() {
        return properties.getUrl();
    }

    protected String getKeyword() {
        return properties.getKeyword();
    }

    protected java.util.List<String> getAtMobiles() {
        return properties.getAtMobiles();
    }

    /**
     * 构造目标平台的请求体。
     */
    protected abstract Map<String, Object> buildPayload(AlertEventVO event);

    @Override
    public void send(AlertEventVO event) {
        if (!isEnabled()) {
            log.debug("[AlertChannel] {} 未启用，跳过发送", getName());
            return;
        }
        try {
            Map<String, Object> payload = buildPayload(event);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);
            restTemplate.postForEntity(getUrl(), request, String.class);
            log.info("[AlertChannel] {} 告警发送成功: alertName={}", getName(), event.getAlertName());
        } catch (Exception e) {
            log.error("[AlertChannel] {} 告警发送失败: alertName={}", getName(), event.getAlertName(), e);
        }
    }
}

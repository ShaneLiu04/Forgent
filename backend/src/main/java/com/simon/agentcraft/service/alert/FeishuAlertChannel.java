package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 飞书群机器人告警通道。
 *
 * <p>使用 interactive 卡片消息，展示效果更清晰。</p>
 */
@Component
public class FeishuAlertChannel extends AbstractWebhookAlertChannel {

    public FeishuAlertChannel(@Qualifier("alertRestTemplate") RestTemplate restTemplate, AlertChannelProperties properties) {
        super(restTemplate, properties.getFeishu());
    }

    @Override
    public String getName() {
        return "feishu";
    }

    @Override
    protected Map<String, Object> buildPayload(AlertEventVO event) {
        String color = "warning".equalsIgnoreCase(event.getSeverity()) ? "orange" : "red";

        Map<String, Object> header = new HashMap<>();
        header.put("title", Map.of("tag", "plain_text", "content", AlertMessageFormatter.summary(event)));
        header.put("template", Map.of("color", color));

        Map<String, Object> config = new HashMap<>();
        config.put("wide_screen_mode", true);

        Map<String, Object> card = new HashMap<>();
        card.put("header", header);
        card.put("config", config);
        card.put("elements", java.util.List.of(
                Map.of("tag", "div", "text",
                        Map.of("tag", "lark_md", "content", AlertMessageFormatter.markdown(event)))
        ));

        Map<String, Object> payload = new HashMap<>();
        payload.put("msg_type", "interactive");
        payload.put("card", card);
        return payload;
    }
}

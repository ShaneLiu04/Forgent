package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 企业微信群机器人告警通道。
 *
 * <p>使用 markdown 类型消息。</p>
 */
@Component
public class WechatWorkAlertChannel extends AbstractWebhookAlertChannel {

    public WechatWorkAlertChannel(@Qualifier("alertRestTemplate") RestTemplate restTemplate, AlertChannelProperties properties) {
        super(restTemplate, properties.getWechatWork());
    }

    @Override
    public String getName() {
        return "wechat_work";
    }

    @Override
    protected Map<String, Object> buildPayload(AlertEventVO event) {
        Map<String, Object> markdown = new HashMap<>();
        markdown.put("content", AlertMessageFormatter.markdown(event));

        Map<String, Object> payload = new HashMap<>();
        payload.put("msgtype", "markdown");
        payload.put("markdown", markdown);
        return payload;
    }
}

package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 钉钉群机器人告警通道。
 *
 * <p>支持 markdown 消息与 @ 手机号。若机器人开启“关键词”安全策略，
 * 请确保 {@code agentcraft.alert.dingtalk.keyword} 出现在正文标题中（默认包含“告警”）。</p>
 */
@Component
public class DingTalkAlertChannel extends AbstractWebhookAlertChannel {

    public DingTalkAlertChannel(@Qualifier("alertRestTemplate") RestTemplate restTemplate, AlertChannelProperties properties) {
        super(restTemplate, properties.getDingtalk());
    }

    @Override
    public String getName() {
        return "dingtalk";
    }

    @Override
    protected Map<String, Object> buildPayload(AlertEventVO event) {
        String keyword = getKeyword();
        String title = (keyword != null && !keyword.isBlank() ? "【" + keyword + "】" : "【告警】")
                + AlertMessageFormatter.summary(event);
        String text = AlertMessageFormatter.markdown(event);
        if (keyword != null && !keyword.isBlank() && !text.contains(keyword)) {
            text = text + "\n> " + keyword;
        }

        Map<String, Object> markdown = new HashMap<>();
        markdown.put("title", title);
        markdown.put("text", text);

        Map<String, Object> at = new HashMap<>();
        List<String> mobiles = getAtMobiles();
        if (mobiles != null && !mobiles.isEmpty()) {
            at.put("atMobiles", mobiles);
            at.put("isAtAll", false);
            String atText = mobiles.stream()
                    .map(m -> "@" + m)
                    .collect(Collectors.joining(" "));
            markdown.put("text", text + "\n\n" + atText);
        } else {
            at.put("isAtAll", false);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("msgtype", "markdown");
        payload.put("markdown", markdown);
        payload.put("at", at);
        return payload;
    }
}

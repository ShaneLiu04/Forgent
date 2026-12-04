package com.simon.agentcraft.service.alert;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 告警通知通道配置属性。
 *
 * <p>所有属性均可通过环境变量注入，未配置时对应通道自动禁用，不影响系统启动。</p>
 */
@Data
@ConfigurationProperties(prefix = "agentcraft.alert")
public class AlertChannelProperties {

    /** 邮件通道 */
    private Email email = new Email();

    /** 钉钉机器人 */
    private Webhook dingtalk = new Webhook();

    /** 企业微信机器人 */
    private Webhook wechatWork = new Webhook();

    /** 飞书机器人 */
    private Webhook feishu = new Webhook();

    /** 短信网关 */
    private Sms sms = new Sms();

    @Data
    public static class Email {
        private boolean enabled;
        private String smtpHost;
        private int smtpPort = 587;
        private boolean tls = true;
        private String from;
        private String username;
        private String password;
        private String to;
    }

    @Data
    public static class Webhook {
        private boolean enabled;
        private String url;
        private String keyword;
        private List<String> atMobiles;
    }

    @Data
    public static class Sms {
        private boolean enabled;
        private String webhookUrl;
        private String apiKey;
        private String templateCode;
        private List<String> toList;
    }
}

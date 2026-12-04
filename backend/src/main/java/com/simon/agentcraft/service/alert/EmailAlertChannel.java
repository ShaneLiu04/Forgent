package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Properties;

/**
 * 邮件告警通道。
 *
 * <p>使用 Spring Mail 发送 HTML 邮件。建议同时在 Alertmanager 中配置 {@code email_configs}
 * 作为兜底；本通道用于后端统一模板、限流、审计。</p>
 */
@Slf4j
@Component
public class EmailAlertChannel implements AlertChannel {

    private final AlertChannelProperties.Email properties;
    private JavaMailSender mailSender;

    public EmailAlertChannel(AlertChannelProperties properties) {
        this.properties = properties.getEmail();
        initMailSender();
    }

    private void initMailSender() {
        if (!StringUtils.hasText(properties.getSmtpHost())
                || !StringUtils.hasText(properties.getUsername())) {
            return;
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(properties.getSmtpHost());
        sender.setPort(properties.getSmtpPort());
        sender.setUsername(properties.getUsername());
        sender.setPassword(properties.getPassword());
        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", String.valueOf(properties.isTls()));
        this.mailSender = sender;
    }

    @Override
    public String getName() {
        return "email";
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled()
                && mailSender != null
                && StringUtils.hasText(properties.getFrom())
                && StringUtils.hasText(properties.getTo());
    }

    @Override
    public void send(AlertEventVO event) {
        if (!isEnabled()) {
            log.debug("[AlertChannel] {} 未启用，跳过发送", getName());
            return;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(properties.getFrom());
            helper.setTo(properties.getTo().split("[,;]"));
            helper.setSubject("【" + event.getSeverity().toUpperCase() + "】AgentCraft-Claw 告警：" + event.getAlertName());
            helper.setText(AlertMessageFormatter.markdown(event).replace("\n", "<br/>"), true);
            mailSender.send(message);
            log.info("[AlertChannel] {} 告警发送成功: alertName={}", getName(), event.getAlertName());
        } catch (Exception e) {
            log.error("[AlertChannel] {} 告警发送失败: alertName={}", getName(), event.getAlertName(), e);
        }
    }
}

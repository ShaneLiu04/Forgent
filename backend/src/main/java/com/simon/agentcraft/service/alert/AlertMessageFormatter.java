package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;
import org.springframework.util.StringUtils;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 告警消息格式化工具。
 */
public final class AlertMessageFormatter {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private AlertMessageFormatter() {
    }

    /**
     * 生成纯文本摘要（一行）。
     */
    public static String summary(AlertEventVO event) {
        return String.format("[%s/%s] %s",
                StringUtils.hasText(event.getAlertName()) ? event.getAlertName() : "unknown",
                StringUtils.hasText(event.getSeverity()) ? event.getSeverity() : "warning",
                StringUtils.hasText(event.getSummary()) ? event.getSummary() : "告警触发");
    }

    /**
     * 生成 Markdown 格式详情。
     */
    public static String markdown(AlertEventVO event) {
        StringBuilder sb = new StringBuilder();
        sb.append("## ").append(summary(event)).append("\n\n");
        if (StringUtils.hasText(event.getDescription())) {
            sb.append("**详情：** ").append(event.getDescription()).append("\n\n");
        }
        sb.append("- **状态：** ").append(event.getStatus()).append("\n");
        sb.append("- **级别：** ").append(event.getSeverity()).append("\n");
        if (event.getStartsAt() != null) {
            sb.append("- **开始时间：** ").append(FORMATTER.format(event.getStartsAt())).append("\n");
        }
        if (event.getExternalURL() != null) {
            sb.append("- [Alertmanager 链接](").append(event.getExternalURL()).append(")\n");
        }
        return sb.toString();
    }

    /**
     * 生成短信/纯文本精简版（控制长度，避免短信分片）。
     */
    public static String smsText(AlertEventVO event) {
        String text = String.format("【AgentCraft-Claw】%s %s %s",
                event.getStatus(),
                summary(event),
                StringUtils.hasText(event.getDescription()) ? event.getDescription() : "");
        return text.length() > 200 ? text.substring(0, 200) + "..." : text;
    }
}

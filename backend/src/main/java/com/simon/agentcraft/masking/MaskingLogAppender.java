package com.simon.agentcraft.masking;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.LoggerContextVO;
import ch.qos.logback.core.AppenderBase;
import ch.qos.logback.core.encoder.Encoder;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Marker;
import org.slf4j.event.KeyValuePair;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏 Appender
 * 继承 Logback 的 AppenderBase，在日志输出前自动脱敏敏感信息
 *
 * <p>使用正则匹配日志内容中的敏感数据（手机号、身份证号、邮箱、银行卡、密码等），
 * 在日志写入目标（控制台、文件、Loki 等）之前进行脱敏处理。</p>
 *
 * <p>配置在 logback-spring.xml 中，作为 CONSOLE appender 使用，
 * 替代默认的 ConsoleAppender，使所有控制台输出自动经过脱敏。</p>
 */
@Slf4j
public class MaskingLogAppender extends AppenderBase<ILoggingEvent> {

    /**
     * 日志编码器（由 Logback 注入）
     */
    private Encoder<ILoggingEvent> encoder;

    /**
     * 手机号正则
     */
    private static final Pattern PHONE_PATTERN = Pattern.compile("1[3-9]\\d{9}");

    /**
     * 身份证号正则（18位或15位）
     */
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("\\d{17}[\\dXx]|\\d{15}");

    /**
     * 邮箱正则
     */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[\\w.-]+@[\\w.-]+\\.\\w+");

    /**
     * 银行卡正则（16-19位数字）
     */
    private static final Pattern BANK_CARD_PATTERN = Pattern.compile("\\d{16,19}");

    /**
     * 密码字段正则（匹配日志中的密码字段值）
     */
    private static final Pattern PASSWORD_PATTERN = Pattern.compile(
            "(?i)(password|passwd|pwd|密钥|密码)[\\s]*[=:][\\s]*([^\\s&,;]+)"
    );

    /**
     * 默认掩码字符
     */
    private static final String MASK = "****";

    public void setEncoder(Encoder<ILoggingEvent> encoder) {
        this.encoder = encoder;
    }

    @Override
    public void start() {
        if (encoder == null) {
            addError("Encoder 未配置，请检查 logback-spring.xml");
            return;
        }
        if (!encoder.isStarted()) {
            encoder.start();
        }
        super.start();
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (event == null || !isStarted()) {
            return;
        }
        // 日志脱敏不区分角色，所有日志统一脱敏（L3_LOG 层级）
        String maskedMessage = maskLogMessage(event.getFormattedMessage());
        // 包装为新的日志事件，只修改格式化消息
        ILoggingEvent maskedEvent = new MaskedLoggingEvent(event, maskedMessage);

        // 使用编码器输出脱敏后的日志事件
        if (encoder != null) {
            try {
                byte[] bytes = encoder.encode(maskedEvent);
                System.out.write(bytes);
                System.out.flush();
            } catch (IOException e) {
                addError("日志脱敏输出失败: " + e.getMessage());
            }
        }
    }

    /**
     * 对日志消息进行脱敏处理
     */
    private String maskLogMessage(String message) {
        if (message == null || message.isEmpty()) {
            return message;
        }

        String result = message;
        // 手机号脱敏：保留前3后4位
        result = maskByPattern(result, PHONE_PATTERN, 3, 4);
        // 身份证号脱敏：保留前3后4位
        result = maskByPattern(result, ID_CARD_PATTERN, 3, 4);
        // 邮箱脱敏：保留前缀1位和域名
        result = maskEmail(result);
        // 银行卡脱敏：保留前4后4位
        result = maskByPattern(result, BANK_CARD_PATTERN, 4, 4);
        // 密码字段脱敏
        result = maskPasswordField(result);

        return result;
    }

    /**
     * 通用正则脱敏：保留前缀和后缀，中间替换为掩码
     */
    private String maskByPattern(String content, Pattern pattern, int keepPrefix, int keepSuffix) {
        Matcher matcher = pattern.matcher(content);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String matched = matcher.group();
            if (matched.length() <= keepPrefix + keepSuffix) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(MASK));
            } else {
                String prefix = matched.substring(0, keepPrefix);
                String suffix = matched.substring(matched.length() - keepSuffix);
                matcher.appendReplacement(sb, Matcher.quoteReplacement(prefix + MASK + suffix));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 邮箱脱敏：保留前缀1位和 @ 后面的域名
     */
    private String maskEmail(String content) {
        Matcher matcher = EMAIL_PATTERN.matcher(content);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String email = matcher.group();
            int atIndex = email.indexOf('@');
            if (atIndex > 1) {
                String prefix = email.substring(0, 1);
                String domain = email.substring(atIndex);
                matcher.appendReplacement(sb, Matcher.quoteReplacement(prefix + MASK + domain));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(MASK));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 密码字段脱敏：将密码值替换为掩码
     */
    private String maskPasswordField(String content) {
        Matcher matcher = PASSWORD_PATTERN.matcher(content);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String fieldName = matcher.group(1);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(fieldName + ":" + MASK));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 内部包装类：实现 ILoggingEvent 接口，代理所有方法调用
     * 仅修改 getFormattedMessage() 返回值为脱敏后的内容
     */
    private static class MaskedLoggingEvent implements ILoggingEvent {

        private final ILoggingEvent delegate;
        private final String maskedFormattedMessage;

        MaskedLoggingEvent(ILoggingEvent delegate, String maskedFormattedMessage) {
            this.delegate = delegate;
            this.maskedFormattedMessage = maskedFormattedMessage;
        }

        @Override
        public String getFormattedMessage() {
            return maskedFormattedMessage;
        }

        @Override
        public String getMessage() {
            return delegate.getMessage();
        }

        @Override
        public Object[] getArgumentArray() {
            return delegate.getArgumentArray();
        }

        @Override
        public String getThreadName() {
            return delegate.getThreadName();
        }

        @Override
        public Level getLevel() {
            return delegate.getLevel();
        }

        @Override
        public String getLoggerName() {
            return delegate.getLoggerName();
        }

        @Override
        public LoggerContextVO getLoggerContextVO() {
            return delegate.getLoggerContextVO();
        }

        @Override
        public IThrowableProxy getThrowableProxy() {
            return delegate.getThrowableProxy();
        }

        @Override
        public StackTraceElement[] getCallerData() {
            return delegate.getCallerData();
        }

        @Override
        public boolean hasCallerData() {
            return delegate.hasCallerData();
        }

        @Override
        public List<Marker> getMarkerList() {
            return delegate.getMarkerList();
        }

        @Override
        public Marker getMarker() {
            return delegate.getMarker();
        }

        @Override
        public long getTimeStamp() {
            return delegate.getTimeStamp();
        }

        @Override
        public long getSequenceNumber() {
            return delegate.getSequenceNumber();
        }

        @Override
        public Map<String, String> getMDCPropertyMap() {
            return delegate.getMDCPropertyMap();
        }

        @Override
        public Map<String, String> getMdc() {
            return delegate.getMdc();
        }

        @Override
        public int getNanoseconds() {
            return delegate.getNanoseconds();
        }

        @Override
        public List<KeyValuePair> getKeyValuePairs() {
            return delegate.getKeyValuePairs();
        }

        @Override
        public void prepareForDeferredProcessing() {
            delegate.prepareForDeferredProcessing();
        }
    }
}
package com.simon.agentcraft.masking;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 脱敏规则管理器
 * 提供内置的敏感数据正则规则（手机号、身份证号、邮箱、银行卡、密码）
 * 并支持自定义规则的动态注册与查询
 *
 * <p>正则表达式经过编译后缓存，确保高性能匹配。</p>
 */
@Slf4j
@Component
public class MaskingRule {

    /**
     * 内置规则名称常量
     */
    public static final String RULE_PHONE = "phone";
    public static final String RULE_ID_CARD = "id-card";
    public static final String RULE_EMAIL = "email";
    public static final String RULE_BANK_CARD = "bank-card";
    public static final String RULE_PASSWORD = "password";

    /**
     * 手机号正则：1 开头，第二位 3-9，后面 9 位数字；前后不能紧邻数字，避免命中长数字串的片段
     */
    private static final String PHONE_PATTERN = "(?<!\\d)1[3-9]\\d{9}(?!\\d)";

    /**
     * 身份证号正则：15 位或 18 位（最后一位可为 X/x）
     */
    private static final String ID_CARD_PATTERN = "(?<![\\dXx])(?:\\d{17}[\\dXx]|\\d{15})(?![\\dXx])";

    /**
     * 邮箱正则：标准邮箱格式
     */
    private static final String EMAIL_PATTERN = "[\\w.-]+@[\\w.-]+\\.\\w+";

    /**
     * 银行卡正则：16-19 位数字
     */
    private static final String BANK_CARD_PATTERN = "(?<!\\d)\\d{16,19}(?!\\d)";

    /**
     * 密码正则：匹配密码字段名或常见密码模式（用于日志场景）
     */
    private static final String PASSWORD_PATTERN = "(?i)(password|passwd|pwd|密钥|密码)[\\s]*[=:][\\s]*[^\\s&]{6,}";

    /**
     * 编译后的正则缓存池
     */
    private final Map<String, Pattern> compiledPatterns = new ConcurrentHashMap<>();

    /**
     * 规则名到脱敏类型的映射
     */
    @Getter
    private final Map<String, MaskingType> ruleTypeMapping = new ConcurrentHashMap<>();

    public MaskingRule() {
        // 初始化内置规则
        registerBuiltInRules();
        log.info("脱敏规则管理器初始化完成，已注册 {} 条内置规则", compiledPatterns.size());
    }

    /**
     * 注册内置脱敏规则
     */
    private void registerBuiltInRules() {
        registerRule(RULE_PHONE, PHONE_PATTERN, MaskingType.PARTIAL);
        registerRule(RULE_ID_CARD, ID_CARD_PATTERN, MaskingType.PARTIAL);
        registerRule(RULE_EMAIL, EMAIL_PATTERN, MaskingType.PARTIAL);
        registerRule(RULE_BANK_CARD, BANK_CARD_PATTERN, MaskingType.PARTIAL);
        registerRule(RULE_PASSWORD, PASSWORD_PATTERN, MaskingType.HASH);
    }

    /**
     * 注册自定义脱敏规则
     *
     * @param ruleName  规则名称
     * @param pattern   正则表达式
     * @param type      脱敏类型
     */
    public void registerRule(String ruleName, String pattern, MaskingType type) {
        compiledPatterns.put(ruleName, Pattern.compile(pattern));
        ruleTypeMapping.put(ruleName, type);
        log.debug("注册脱敏规则: name={}, type={}, pattern={}", ruleName, type, pattern);
    }

    /**
     * 根据规则名获取编译后的正则 Pattern
     *
     * @param ruleName 规则名称
     * @return 编译后的 Pattern，不存在时返回 null
     */
    public Pattern getPattern(String ruleName) {
        return compiledPatterns.get(ruleName);
    }

    /**
     * 根据规则名获取对应的脱敏类型
     *
     * @param ruleName 规则名称
     * @return 脱敏类型，不存在时返回 PARTIAL
     */
    public MaskingType getType(String ruleName) {
        return ruleTypeMapping.getOrDefault(ruleName, MaskingType.PARTIAL);
    }

    /**
     * 匹配输入字符串是否命中指定规则
     *
     * @param ruleName 规则名称
     * @param input    输入字符串
     * @return true 表示匹配
     */
    public boolean matches(String ruleName, String input) {
        Pattern pattern = compiledPatterns.get(ruleName);
        if (pattern == null || input == null) {
            return false;
        }
        return pattern.matcher(input).find();
    }

    /**
     * 扫描输入字符串，返回匹配到的规则名称（首次匹配）
     *
     * @param input 输入字符串
     * @return 匹配的规则名，无匹配时返回 null
     */
    public String detectRule(String input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, Pattern> entry : compiledPatterns.entrySet()) {
            if (entry.getValue().matcher(input).find()) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * 获取所有已注册规则名称
     */
    public java.util.Set<String> getAllRuleNames() {
        return new java.util.HashSet<>(compiledPatterns.keySet());
    }
}

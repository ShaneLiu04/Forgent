package com.simon.agentcraft.masking;

import cn.hutool.crypto.digest.DigestUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 数据脱敏引擎核心
 * 提供对对象和字符串的脱敏处理能力
 *
 * <p>支持按角色精细化控制：ADMIN 角色默认不脱敏，其他角色按配置脱敏。</p>
 * <p>正则表达式使用编译缓存，确保高性能。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataMaskingEngine {

    private static final Pattern EMAIL_SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final java.util.List<String> BUILT_IN_ORDER = java.util.List.of(
            MaskingRule.RULE_ID_CARD, MaskingRule.RULE_BANK_CARD, MaskingRule.RULE_PHONE,
            MaskingRule.RULE_EMAIL, MaskingRule.RULE_PASSWORD);

    private final MaskingRule maskingRule;
    private final MaskingConfig maskingConfig;

    /**
     * 自定义正则编译缓存（key: 正则表达式字符串）
     */
    private final Map<String, Pattern> customPatternCache = new ConcurrentHashMap<>();

    /**
     * 默认掩码字符
     */
    private static final String DEFAULT_MASK = "*";

    /**
     * 对对象进行脱敏处理
     *
     * @param obj     目标对象
     * @param level   当前脱敏层级（与字段配置的 level 比较）
     * @param userRole 当前用户角色
     * @return 脱敏后的对象（如果是基本类型或字符串，返回脱敏后的值；如果是对象，原地修改字段）
     */
    public Object mask(Object obj, MaskingLevel level, String userRole) {
        if (obj == null) {
            return null;
        }
        if (!maskingConfig.isEnabled()) {
            return obj;
        }
        // ADMIN 角色默认不脱敏
        if (maskingConfig.isBypassMasking(userRole)) {
            log.debug("用户角色 {} 命中免脱敏策略，跳过脱敏", userRole);
            return obj;
        }

        if (obj instanceof String str) {
            return mask(str, MaskingType.PARTIAL, userRole, DEFAULT_MASK, 3, 4);
        }

        // 处理对象字段
        maskObjectFields(obj, level, userRole);
        return obj;
    }

    /**
     * 对字符串进行脱敏处理
     *
     * @param value 原始字符串
     * @param type  脱敏类型
     * @return 脱敏后的字符串
     */
    public String mask(String value, MaskingType type) {
        return mask(value, type, null, DEFAULT_MASK, 3, 4);
    }

    /**
     * 对字符串进行带参数的脱敏处理
     *
     * @param value       原始字符串
     * @param type        脱敏类型
     * @param replacement 替换字符
     * @param keepPrefix  保留前缀长度
     * @param keepSuffix  保留后缀长度
     * @return 脱敏后的字符串
     */
    public String mask(String value, MaskingType type, String replacement,
                       int keepPrefix, int keepSuffix) {
        return mask(value, type, null, replacement, keepPrefix, keepSuffix);
    }

    /**
     * 完整参数脱敏方法
     *
     * @param value       原始字符串
     * @param type        脱敏类型
     * @param userRole    用户角色（用于判断是否需要脱敏）
     * @param replacement 替换字符
     * @param keepPrefix  保留前缀长度
     * @param keepSuffix  保留后缀长度
     * @return 脱敏后的字符串
     */
    public String mask(String value, MaskingType type, String userRole,
                       String replacement, int keepPrefix, int keepSuffix) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (!maskingConfig.isEnabled()) {
            return value;
        }
        // 检查角色是否免脱敏
        if (userRole != null && maskingConfig.isBypassMasking(userRole)) {
            return value;
        }

        String effectiveReplacement = (replacement != null && !replacement.isEmpty())
                ? replacement : DEFAULT_MASK;

        return switch (type) {
            case FULL -> applyFullMask(value, effectiveReplacement);
            case PARTIAL -> applyPartialMask(value, effectiveReplacement, keepPrefix, keepSuffix);
            case HASH -> applyHashMask(value);
            case REPLACE -> applyReplaceMask(value, effectiveReplacement);
            case AES -> applyAesMask(value);
            default -> value;
        };
    }

    /**
     * 使用内置规则对字符串进行脱敏（自动检测规则）
     *
     * @param value    原始字符串
     * @param userRole 用户角色
     * @return 脱敏后的字符串
     */
    public String maskByRule(String value, String userRole) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (userRole != null && maskingConfig.isBypassMasking(userRole)) {
            return value;
        }

        String detectedRule = maskingRule.detectRule(value);
        if (detectedRule == null) {
            return value;
        }

        MaskingType type = maskingRule.getType(detectedRule);
        return mask(value, type, userRole, DEFAULT_MASK, 3, 4);
    }

    /**
     * 递归脱敏对象字段
     */
    private void maskObjectFields(Object obj, MaskingLevel level, String userRole) {
        if (obj == null) {
            return;
        }

        Class<?> clazz = obj.getClass();
        // 判断类是否标记了 @SensitiveData
        boolean classSensitive = clazz.isAnnotationPresent(SensitiveData.class);
        SensitiveData classAnnotation = clazz.getAnnotation(SensitiveData.class);

        for (Field field : clazz.getDeclaredFields()) {
            try {
                field.setAccessible(true);
                Object fieldValue = field.get(obj);
                if (fieldValue == null) {
                    continue;
                }

                SensitiveField annotation = field.getAnnotation(SensitiveField.class);

                if (annotation != null) {
                    // 字段级别显式标注了 @SensitiveField
                    if (shouldMaskForLevel(annotation.level(), level, userRole, annotation.roles())) {
                        String maskedValue = maskFieldValue(fieldValue, annotation, userRole);
                        if (maskedValue != null) {
                            field.set(obj, maskedValue);
                        }
                    }
                    // 递归处理嵌套对象（如果标记了 @SensitiveData 或字段类型是对象）
                    if (annotation.type() != MaskingType.HASH && annotation.type() != MaskingType.AES) {
                        if (isComplexObject(fieldValue)) {
                            maskObjectFields(fieldValue, level, userRole);
                        }
                    }
                } else if (classSensitive && classAnnotation.recursive()) {
                    // 类级别标记了 @SensitiveData，递归处理嵌套对象
                    if (isComplexObject(fieldValue)) {
                        maskObjectFields(fieldValue, level, userRole);
                    }
                }
            } catch (IllegalAccessException e) {
                log.warn("脱敏字段访问失败: {}.{}", clazz.getSimpleName(), field.getName());
            }
        }
    }

    /**
     * 判断字段值是否为复杂对象（需要递归处理）
     */
    private boolean isComplexObject(Object value) {
        if (value == null) {
            return false;
        }
        Class<?> clazz = value.getClass();
        return !clazz.isPrimitive()
                && !clazz.isArray()
                && !(value instanceof String)
                && !(value instanceof Number)
                && !(value instanceof Boolean)
                && !(value instanceof java.util.Collection)
                && !(value instanceof java.util.Map);
    }

    /**
     * 判断当前层级是否需要脱敏
     */
    private boolean shouldMaskForLevel(MaskingLevel fieldLevel, MaskingLevel currentLevel,
                                       String userRole, String[] roles) {
        // 层级判断：当前层级 >= 字段要求层级时才脱敏
        if (currentLevel.ordinal() < fieldLevel.ordinal()) {
            return false;
        }
        // 角色判断：如果指定了特定角色，只有当前角色在列表中才脱敏
        if (roles != null && roles.length > 0) {
            boolean roleMatched = false;
            for (String role : roles) {
                if (role.equalsIgnoreCase(userRole)) {
                    roleMatched = true;
                    break;
                }
            }
            return roleMatched;
        }
        // 默认所有角色（除 ADMIN 外）都脱敏
        return true;
    }

    /**
     * 对字段值进行脱敏
     */
    private String maskFieldValue(Object fieldValue, SensitiveField annotation, String userRole) {
        if (!(fieldValue instanceof String value)) {
            return null;
        }

        MaskingType type = annotation.type();
        String replacement = annotation.replacement();
        int keepPrefix = annotation.keepPrefix();
        int keepSuffix = annotation.keepSuffix();

        // 如果字段指定了自定义正则，先检测是否匹配
        String customPattern = annotation.pattern();
        if (customPattern != null && !customPattern.isEmpty()) {
            Pattern pattern = customPatternCache.computeIfAbsent(customPattern, Pattern::compile);
            if (!pattern.matcher(value).find()) {
                return null; // 不匹配自定义正则，不脱敏
            }
        }

        return mask(value, type, userRole, replacement, keepPrefix, keepSuffix);
    }

    // ==================== 脱敏策略实现 ====================

    /**
     * 全掩码：将字符串全部替换为掩码字符
     */
    private String applyFullMask(String value, String maskChar) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            sb.append(maskChar);
        }
        return sb.toString();
    }

    /**
     * 部分掩码：保留前缀和后缀，中间用掩码字符替换
     */
    private String applyPartialMask(String value, String maskChar, int keepPrefix, int keepSuffix) {
        if (EMAIL_SHAPE.matcher(value).matches()) {
            return applyEmailMask(value, maskChar);
        }
        if (value.length() <= keepPrefix + keepSuffix) {
            return applyFullMask(value, maskChar);
        }
        String prefix = value.substring(0, keepPrefix);
        String suffix = value.substring(value.length() - keepSuffix);
        int maskLength = value.length() - keepPrefix - keepSuffix;
        StringBuilder mask = new StringBuilder();
        for (int i = 0; i < maskLength; i++) {
            mask.append(maskChar);
        }
        return prefix + mask + suffix;
    }

    /**
     * 邮箱掩码：保留本地部分首字符与完整域名，掩码长度固定以免泄露用户名长度，如 z****@example.com
     */
    private String applyEmailMask(String value, String maskChar) {
        int at = value.lastIndexOf('@');
        return value.charAt(0) + maskChar.repeat(4) + value.substring(at);
    }

    /**
     * 哈希脱敏：使用 SHA-256 哈希
     */
    private String applyHashMask(String value) {
        return DigestUtil.sha256Hex(value);
    }

    /**
     * 替换脱敏：用固定字符串替换
     */
    private String applyReplaceMask(String value, String replacement) {
        return replacement;
    }

    /**
     * AES 加密脱敏（当前使用占位，实际项目中可集成 AES 工具）
     */
    private String applyAesMask(String value) {
        // AES 加密需要密钥管理，这里使用 SHA-256 作为占位
        // 实际项目中建议集成 Hutool 的 AES 或 Jasypt
        log.debug("AES 脱敏使用 SHA-256 占位，建议后续集成 AES 密钥管理");
        return "AES_" + DigestUtil.sha256Hex(value).substring(0, 16);
    }

    /**
     * 对字符串内容按正则进行脱敏替换（用于日志场景）
     *
     * @param content  原始内容
     * @param userRole 用户角色
     * @return 脱敏后的内容
     */
    public String maskContentByRegex(String content, String userRole) {
        if (content == null || content.isEmpty()) {
            return content;
        }
        if (userRole != null && maskingConfig.isBypassMasking(userRole)) {
            return content;
        }

        String result = content;
        for (Map.Entry<String, Pattern> entry : getAllCompiledPatterns().entrySet()) {
            String ruleName = entry.getKey();
            Pattern pattern = entry.getValue();
            MaskingType type = maskingRule.getType(ruleName);

            java.util.regex.Matcher matcher = pattern.matcher(result);
            StringBuilder sb = new StringBuilder();
            while (matcher.find()) {
                String matched = matcher.group();
                String masked = mask(matched, type, userRole, DEFAULT_MASK, 3, 4);
                matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(masked));
            }
            matcher.appendTail(sb);
            result = sb.toString();
        }
        return result;
    }

    /**
     * 获取所有已编译的正则（内置 + 自定义）
     */
    private Map<String, Pattern> getAllCompiledPatterns() {
        // 顺序敏感：长数字（身份证、银行卡）必须先于手机号处理，否则会被截成片段替换
        Map<String, Pattern> allPatterns = new java.util.LinkedHashMap<>();
        for (String ruleName : BUILT_IN_ORDER) {
            Pattern p = maskingRule.getPattern(ruleName);
            if (p != null) {
                allPatterns.put(ruleName, p);
            }
        }
        for (String ruleName : maskingRule.getAllRuleNames()) {
            Pattern p = maskingRule.getPattern(ruleName);
            if (p != null) {
                allPatterns.putIfAbsent(ruleName, p);
            }
        }
        // 自定义规则（从配置加载）
        for (Map.Entry<String, MaskingConfig.RuleConfig> entry : maskingConfig.getRules().entrySet()) {
            String name = entry.getKey();
            String regex = entry.getValue().getPattern();
            if (regex != null && !regex.isEmpty()) {
                allPatterns.put(name, customPatternCache.computeIfAbsent(regex, Pattern::compile));
            }
        }
        return allPatterns;
    }
}

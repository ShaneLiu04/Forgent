package com.simon.agentcraft.masking;

import java.lang.annotation.*;

/**
 * 敏感字段注解
 * 标记在实体类字段上，声明该字段包含敏感信息，需要按配置进行脱敏处理
 *
 * <p>支持按角色精细控制：ADMIN 角色默认不脱敏，其他角色按配置脱敏。</p>
 * <p>支持自定义正则表达式和替换字符，满足个性化脱敏需求。</p>
 */
@Target({ElementType.FIELD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SensitiveField {

    /**
     * 脱敏类型，默认为部分掩码
     */
    MaskingType type() default MaskingType.PARTIAL;

    /**
     * 脱敏生效层级，默认为应用层（L2_API）
     * 只有当前层级 >= 此配置时才生效
     */
    MaskingLevel level() default MaskingLevel.L2_API;

    /**
     * 自定义正则表达式，用于匹配需要脱敏的内容
     * 如果为空，则使用内置规则或字段类型推断
     */
    String pattern() default "";

    /**
     * 替换字符，用于 FULL 或 REPLACE 类型时的替换内容
     * 默认使用 "*" 进行掩码
     */
    String replacement() default "*";

    /**
     * 指定需要脱敏的角色列表
     * 默认空数组表示所有角色（除 ADMIN 外）都需要脱敏
     * 如果指定了具体角色，则只有这些角色会触发脱敏
     */
    String[] roles() default {};

    /**
     * 保留前缀字符数，用于 PARTIAL 类型
     * 默认保留前3位
     */
    int keepPrefix() default 3;

    /**
     * 保留后缀字符数，用于 PARTIAL 类型
     * 默认保留后4位
     */
    int keepSuffix() default 4;
}

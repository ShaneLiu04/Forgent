package com.simon.agentcraft.masking;

import java.lang.annotation.*;

/**
 * 敏感数据类注解
 * 标记整个类包含敏感信息，类中所有字段默认需要脱敏处理
 *
 * <p>当类标记此注解后，所有未显式标注 {@link SensitiveField} 的字段
 * 也会根据默认策略进行脱敏检查。</p>
 */
@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SensitiveData {

    /**
     * 默认脱敏类型，应用于类中所有未单独标注的字段
     */
    MaskingType defaultType() default MaskingType.PARTIAL;

    /**
     * 默认脱敏层级
     */
    MaskingLevel defaultLevel() default MaskingLevel.L2_API;

    /**
     * 是否递归处理嵌套对象
     */
    boolean recursive() default true;
}

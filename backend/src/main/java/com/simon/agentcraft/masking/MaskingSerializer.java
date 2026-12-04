package com.simon.agentcraft.masking;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.impl.UnknownSerializer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.lang.reflect.Field;

/**
 * 自定义 Jackson 序列化器
 * 在 JSON 序列化时自动扫描字段上的 @SensitiveField 注解
 * 根据当前用户角色和脱敏层级决定是否脱敏
 * 支持递归脱敏（嵌套对象）
 *
 * <p>作为默认的 Object 序列化器注册到 Jackson Module 中，
 * 对所有输出到前端的 JSON 响应自动生效。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaskingSerializer extends JsonSerializer<Object> {

    private final DataMaskingEngine dataMaskingEngine;

    @Override
    public void serialize(Object value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        if (value == null) {
            gen.writeNull();
            return;
        }

        // 如果是字符串，检查是否需要脱敏（当前字段上下文）
        if (value instanceof String strValue) {
            // 尝试获取当前字段的上下文信息
            String maskedValue = maskStringIfNeeded(strValue);
            gen.writeString(maskedValue);
            return;
        }

        // 如果是基本类型，直接序列化（使用默认序列化器避免递归）
        if (isPrimitiveOrWrapper(value.getClass())) {
            serializers.defaultSerializeValue(value, gen);
            return;
        }

        // 处理对象：先进行脱敏处理，再使用默认序列化器写出
        // 避免递归：使用 defaultSerializeValue 而不是 writeObject
        String currentRole = MaskingContext.getCurrentRole();
        MaskingLevel currentLevel = MaskingLevel.L2_API; // Jackson 序列化默认在 API 层

        // 如果对象本身标记了 @SensitiveData，先进行对象级脱敏
        if (value.getClass().isAnnotationPresent(SensitiveData.class)) {
            dataMaskingEngine.mask(value, currentLevel, currentRole);
        }

        // 使用具体类型的序列化器写出对象，避免递归调用 MaskingSerializer
        JsonSerializer<Object> valueSerializer = serializers.findValueSerializer(value.getClass());
        if (valueSerializer == this || valueSerializer instanceof UnknownSerializer) {
            // 兜底：直接写出字段，防止循环
            gen.writeObject(value);
        } else {
            valueSerializer.serialize(value, gen, serializers);
        }
    }

    /**
     * 检查字符串是否需要脱敏
     * 此方法在序列化上下文中尝试检测字段注解
     */
    private String maskStringIfNeeded(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        String currentRole = MaskingContext.getCurrentRole();
        // 使用引擎的自动规则检测进行脱敏
        return dataMaskingEngine.maskByRule(value, currentRole);
    }

    /**
     * 判断是否为基本类型或包装类型
     */
    private boolean isPrimitiveOrWrapper(Class<?> clazz) {
        return clazz.isPrimitive()
                || clazz == String.class
                || clazz == Integer.class
                || clazz == Long.class
                || clazz == Double.class
                || clazz == Float.class
                || clazz == Boolean.class
                || clazz == Short.class
                || clazz == Byte.class
                || clazz == Character.class
                || Number.class.isAssignableFrom(clazz);
    }

    /**
     * 判断是否能处理此类型（Object 类型可以处理所有对象）
     */
    @Override
    public Class<Object> handledType() {
        return Object.class;
    }
}

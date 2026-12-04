package com.simon.agentcraft.masking;

import com.fasterxml.jackson.databind.module.SimpleModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 自定义 Jackson Module
 * 注册 MaskingSerializer 为默认的 Object 序列化器
 * 使得所有 Jackson 序列化输出自动经过脱敏处理
 */
@Slf4j
@Component
public class MaskingModule extends SimpleModule {

    public MaskingModule(MaskingSerializer maskingSerializer) {
        super("MaskingModule");
        // 将 MaskingSerializer 注册为 String 类型的序列化器
        // 字符串在序列化时自动经过脱敏规则处理
        super.addSerializer(String.class, maskingSerializer);
        log.info("MaskingModule 已注册，Object 序列化将自动经过脱敏处理");
    }
}

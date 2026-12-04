package com.simon.agentcraft.masking;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 脱敏类型枚举
 * 定义数据脱敏的各种策略方式
 */
@Getter
@RequiredArgsConstructor
public enum MaskingType {

    /**
     * 全掩码：将敏感信息全部替换为掩码字符
     * 例如：138****8888
     */
    FULL("全掩码"),

    /**
     * 部分掩码：保留前后部分字符，中间用掩码字符替换
     * 例如手机号保留前3后4位：138****8888
     */
    PARTIAL("部分掩码"),

    /**
     * 哈希脱敏：使用 SHA-256 等算法对敏感信息进行哈希处理
     * 结果不可逆，适用于密码等场景
     */
    HASH("哈希脱敏"),

    /**
     * 替换脱敏：用固定的虚拟值或自定义替换字符串替换敏感信息
     * 例如用 "[隐藏]" 替换
     */
    REPLACE("替换脱敏"),

    /**
     * 加密脱敏：使用 AES 等对称加密算法加密敏感信息
     * 可逆，需要密钥才能解密
     */
    AES("加密脱敏");

    private final String description;
}

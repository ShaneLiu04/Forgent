package com.simon.agentcraft.masking;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * 脱敏配置类
 * 从 application.yml 的 agentcraft.masking 节点加载配置
 * 支持动态热更新（通过 Spring Cloud Config 或环境变量刷新）
 */
@Slf4j
@Data
@Configuration
@ConfigurationProperties(prefix = "agentcraft.masking")
public class MaskingConfig {

    /**
     * 是否启用脱敏引擎
     */
    private boolean enabled = true;

    /**
     * 默认脱敏层级
     */
    private MaskingLevel defaultLevel = MaskingLevel.L2_API;

    /**
     * 自定义规则配置（由管理员在配置文件中定义）
     * key: 规则名称
     * value: 规则配置（pattern + type）
     */
    private Map<String, RuleConfig> rules = new HashMap<>();

    /**
     * 角色脱敏策略
     * key: 角色名称
     * value: 该角色对应的脱敏类型（NONE 表示不脱敏）
     */
    private Map<String, String> rolePolicies = new HashMap<>();

    /**
     * 初始化默认角色策略
     */
    @PostConstruct
    public void init() {
        // 默认角色策略：ADMIN 不脱敏，USER 全掩码，AUDITOR 部分掩码
        if (rolePolicies.isEmpty()) {
            rolePolicies.put("ADMIN", "NONE");
            rolePolicies.put("USER", "FULL");
            rolePolicies.put("AUDITOR", "PARTIAL");
        }

        // 校验规则配置
        if (rules != null && !rules.isEmpty()) {
            rules.forEach((name, cfg) -> {
                log.info("加载自定义脱敏规则: name={}, pattern={}, type={}", name, cfg.getPattern(), cfg.getType());
            });
        }

        log.info("脱敏配置加载完成: enabled={}, defaultLevel={}, rulesCount={}, rolePolicies={}",
                enabled, defaultLevel, rules.size(), rolePolicies.keySet());
    }

    /**
     * 根据角色名称获取该角色的脱敏策略
     *
     * @param role 角色名称（如 ADMIN、USER）
     * @return 对应策略，默认 PARTIAL
     */
    public MaskingType getRoleMaskingType(String role) {
        if (role == null || role.isEmpty()) {
            return MaskingType.FULL; // 未识别角色默认全掩码
        }
        String policy = rolePolicies.get(role.toUpperCase());
        if (policy == null || policy.isEmpty()) {
            return MaskingType.FULL; // 未配置角色默认全掩码
        }
        if ("NONE".equalsIgnoreCase(policy)) {
            return null; // 返回 null 表示不脱敏
        }
        try {
            return MaskingType.valueOf(policy.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("未知的角色脱敏策略: role={}, policy={}，使用默认 FULL", role, policy);
            return MaskingType.FULL;
        }
    }

    /**
     * 判断是否允许该角色查看原始数据
     *
     * @param role 角色名称
     * @return true 表示不脱敏（如 ADMIN）
     */
    public boolean isBypassMasking(String role) {
        if (role == null || role.isEmpty()) {
            return false;
        }
        String policy = rolePolicies.get(role.toUpperCase());
        return "NONE".equalsIgnoreCase(policy);
    }

    /**
     * 单条规则配置项
     */
    @Data
    public static class RuleConfig {
        /**
         * 正则表达式
         */
        private String pattern;
        /**
         * 脱敏类型
         */
        private String type;
        /**
         * 替换字符（可选）
         */
        private String replacement;
    }
}

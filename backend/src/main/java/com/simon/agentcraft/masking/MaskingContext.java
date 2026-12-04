package com.simon.agentcraft.masking;

import lombok.extern.slf4j.Slf4j;

/**
 * 脱敏上下文
 * 使用 ThreadLocal 存储当前请求的用户角色信息
 * 确保线程安全，每个请求独立存储角色上下文
 *
 * <p>使用 Spring 拦截器在每个请求开始时设置角色，请求结束时清除。</p>
 */
@Slf4j
public class MaskingContext {

    /**
     * ThreadLocal 存储当前用户角色
     */
    private static final ThreadLocal<String> CURRENT_ROLE = new ThreadLocal<>();

    /**
     * ThreadLocal 存储当前请求是否已设置角色（用于调试和审计）
     */
    private static final ThreadLocal<Boolean> CONTEXT_SET = ThreadLocal.withInitial(() -> false);

    private MaskingContext() {
        // 工具类禁止实例化
    }

    /**
     * 设置当前请求的用户角色
     *
     * @param role 用户角色（如 ADMIN、USER、AUDITOR）
     */
    public static void setCurrentRole(String role) {
        if (role != null && !role.isEmpty()) {
            CURRENT_ROLE.set(role.toUpperCase());
            CONTEXT_SET.set(true);
            log.debug("脱敏上下文设置角色: {}", role);
        }
    }

    /**
     * 获取当前请求的用户角色
     *
     * @return 用户角色，未设置时返回 null
     */
    public static String getCurrentRole() {
        return CURRENT_ROLE.get();
    }

    /**
     * 判断当前上下文是否已设置角色
     *
     * @return true 表示已设置
     */
    public static boolean isContextSet() {
        return Boolean.TRUE.equals(CONTEXT_SET.get());
    }

    /**
     * 清除当前线程的脱敏上下文
     * 必须在请求结束时调用，防止内存泄漏
     */
    public static void clear() {
        CURRENT_ROLE.remove();
        CONTEXT_SET.remove();
        log.debug("脱敏上下文已清除");
    }

    /**
     * 获取当前角色的脱敏类型（从配置中读取）
     *
     * @param maskingConfig 脱敏配置
     * @return 该角色对应的脱敏类型
     */
    public static MaskingType getRoleMaskingType(MaskingConfig maskingConfig) {
        String role = getCurrentRole();
        if (role == null) {
            return MaskingType.FULL; // 未识别角色默认全掩码
        }
        return maskingConfig.getRoleMaskingType(role);
    }
}

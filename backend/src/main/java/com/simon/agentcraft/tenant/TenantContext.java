package com.simon.agentcraft.tenant;

import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/**
 * 租户上下文持有者（全局唯一实现）
 *
 * <p>使用普通 ThreadLocal：线程池中的线程会被复用，InheritableThreadLocal 会把首个请求的租户
 * 永久遗留给池化线程，造成跨租户串数据。跨线程传递请使用 {@link #wrap(Runnable)} / {@link #wrap(Supplier)}。</p>
 */
@Slf4j
public final class TenantContext {

    private static final ThreadLocal<String> TENANT_HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void setCurrentTenantId(String tenantId) {
        TENANT_HOLDER.set(tenantId);
        log.debug("[租户上下文] 设置当前租户ID: {}", tenantId);
    }

    public static String getCurrentTenantId() {
        return TENANT_HOLDER.get();
    }

    public static void clear() {
        TENANT_HOLDER.remove();
    }

    public static boolean hasTenant() {
        return TENANT_HOLDER.get() != null;
    }

    /**
     * 捕获当前线程的租户，并在目标线程执行期间恢复，执行完毕后还原。
     */
    public static Runnable wrap(Runnable task) {
        String captured = TENANT_HOLDER.get();
        return () -> {
            String previous = TENANT_HOLDER.get();
            try {
                if (captured != null) {
                    TENANT_HOLDER.set(captured);
                } else {
                    TENANT_HOLDER.remove();
                }
                task.run();
            } finally {
                if (previous != null) {
                    TENANT_HOLDER.set(previous);
                } else {
                    TENANT_HOLDER.remove();
                }
            }
        };
    }

    public static <T> Supplier<T> wrap(Supplier<T> task) {
        String captured = TENANT_HOLDER.get();
        return () -> {
            String previous = TENANT_HOLDER.get();
            try {
                if (captured != null) {
                    TENANT_HOLDER.set(captured);
                } else {
                    TENANT_HOLDER.remove();
                }
                return task.get();
            } finally {
                if (previous != null) {
                    TENANT_HOLDER.set(previous);
                } else {
                    TENANT_HOLDER.remove();
                }
            }
        };
    }
}

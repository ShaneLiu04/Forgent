package com.simon.agentcraft.security.rbac.annotation;

import java.lang.annotation.*;

/**
 * 权限控制注解
 * 用于 Controller 方法上的资源级权限控制
 *
 * <p>示例：</p>
 * <pre>{@code
 * @RequirePermission(resourceType = "KNOWLEDGE_BASE", action = "WRITE")
 * @PostMapping("/knowledge/upload")
 * public Result<?> upload(...) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequirePermission {

    /** 资源类型：KNOWLEDGE_BASE, TOOL, PROMPT_TEMPLATE, EXPERIMENT, USER, SYSTEM */
    String resourceType();

    /** 操作类型：READ, WRITE, DELETE, EXECUTE, ADMIN */
    String action();

    /** 资源ID SpEL 表达式（可选，用于指定具体资源） */
    String resourceId() default "";
}

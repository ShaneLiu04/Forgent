package com.simon.agentcraft.tenant;

import java.lang.annotation.*;

/**
 * 租户隔离表注解
 * 标记此注解的实体对应的数据表会自动注入 tenant_id 条件
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE})
public @interface TenantTable {
}

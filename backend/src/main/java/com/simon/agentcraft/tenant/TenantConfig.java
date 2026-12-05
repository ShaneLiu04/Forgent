package com.simon.agentcraft.tenant;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 多租户配置类
 * 注册租户拦截器到 MyBatis Plus 拦截器链
 * 自动扫描 @TenantTable 注解，收集需要租户隔离的表名
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "agentcraft.tenant", name = "enabled", havingValue = "true", matchIfMissing = false)
public class TenantConfig {

    @Getter
    @Setter
    @Value("${agentcraft.tenant.default-tenant-id:default}")
    private String defaultTenantId;

    @Getter
    @Setter
    @Value("${agentcraft.tenant.header-name:X-Tenant-Id}")
    private String headerName;

    /**
     * 是否信任客户端 Header 中的租户 ID。默认关闭：普通用户可伪造该 Header 越权访问其他租户。
     * 只有在前置网关已剥离/重写该 Header 的可信部署中才应开启。
     */
    @Getter
    @Setter
    @Value("${agentcraft.tenant.allow-header:false}")
    private boolean allowHeader;

    @Getter
    @Setter
    @Value("${agentcraft.tenant.domain:}")
    private String domain;

    @Getter
    @Setter
    @Value("${agentcraft.tenant.white-list-tables:}")
    private String whiteListTablesStr;

    private Set<String> whiteListTableSet;
    private Set<String> tenantTableSet;

    @PostConstruct
    public void init() {
        // 1. 解析白名单表
        whiteListTableSet = new HashSet<>();
        if (whiteListTablesStr != null && !whiteListTablesStr.isBlank()) {
            whiteListTableSet = Arrays.stream(whiteListTablesStr.split(","))
                    .map(String::trim)
                    .map(String::toLowerCase)
                    .collect(Collectors.toSet());
        }

        // 2. 扫描 @TenantTable 注解的实体，收集表名
        tenantTableSet = scanTenantTables();

        log.info("[多租户配置] 初始化完成，默认租户: {}, Header名称: {}, 信任Header: {}, 白名单表: {}, 租户隔离表: {}",
                defaultTenantId, headerName, allowHeader, whiteListTableSet, tenantTableSet);
        if (allowHeader) {
            log.warn("[多租户配置] 已开启客户端 Header 租户解析；请确认前置网关会剥离并重写 {}，否则存在越权风险", headerName);
        }
    }

    /**
     * 扫描 classpath 中带 @TenantTable 注解的实体类
     */
    private Set<String> scanTenantTables() {
        Set<String> tables = new HashSet<>();
        try {
            ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new AnnotationTypeFilter(TenantTable.class));
            String basePackage = "com.simon.agentcraft.entity";
            for (BeanDefinition bd : scanner.findCandidateComponents(basePackage)) {
                Class<?> clazz = Class.forName(bd.getBeanClassName());
                TableName tableName = clazz.getAnnotation(TableName.class);
                if (tableName != null) {
                    String name = tableName.value().toLowerCase().replace("`", "");
                    tables.add(name);
                }
            }
        } catch (Exception e) {
            log.warn("[多租户配置] 扫描 @TenantTable 注解失败: {}", e.getMessage());
        }
        return tables;
    }

    /**
     * 注册租户拦截器到 MyBatis Plus 拦截器链
     */
    @Bean
    public TenantInterceptor tenantInterceptor() {
        return new TenantInterceptor(whiteListTableSet, tenantTableSet);
    }

    /**
     * 判断多租户是否已启用
     */
    public static boolean isEnabled() {
        return true;
    }

    public Set<String> getWhiteListTables() {
        return whiteListTableSet;
    }

    public Set<String> getTenantTables() {
        return tenantTableSet;
    }
}

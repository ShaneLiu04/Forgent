package com.simon.agentcraft.tenant;

import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;

/**
 * MyBatis Plus 租户拦截器
 * 自动为带 @TenantTable 注解的表注入 tenant_id 条件
 * 白名单表不注入租户条件
 */
@Slf4j
public class TenantInterceptor implements InnerInterceptor {

    private final Set<String> whiteListTables;
    private final Set<String> tenantTables;

    public TenantInterceptor(Set<String> whiteListTables, Set<String> tenantTables) {
        this.whiteListTables = whiteListTables;
        this.tenantTables = tenantTables;
    }

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter,
                            RowBounds rowBounds, ResultHandler resultHandler, BoundSql boundSql) throws SQLException {
        if (!TenantConfig.isEnabled()) {
            return;
        }
        String tenantId = TenantContext.getCurrentTenantId();
        if (tenantId == null) {
            return;
        }
        String originalSql = boundSql.getSql();
        try {
            Select select = (Select) CCJSqlParserUtil.parse(originalSql);
            if (select.getSelectBody() instanceof PlainSelect) {
                PlainSelect plainSelect = (PlainSelect) select.getSelectBody();
                // 获取表名并检查是否需要租户隔离
                String tableName = extractTableName(plainSelect);
                if (!isTenantTable(tableName)) {
                    return;
                }
                // 注入 tenant_id 条件
                Expression tenantCondition = createTenantCondition(tenantId);
                Expression where = plainSelect.getWhere();
                if (where == null) {
                    plainSelect.setWhere(tenantCondition);
                } else {
                    plainSelect.setWhere(new AndExpression(where, tenantCondition));
                }
                reflectSetSql(boundSql, select.toString());
                log.debug("[租户拦截] SELECT 注入 tenant_id: {}, table: {}", tenantId, tableName);
            }
        } catch (Exception e) {
            log.warn("[租户拦截] SQL 解析失败，跳过注入: {}", originalSql);
        }
    }

    @Override
    public void beforeUpdate(Executor executor, MappedStatement ms, Object parameter) throws SQLException {
        if (!TenantConfig.isEnabled()) {
            return;
        }
        String tenantId = TenantContext.getCurrentTenantId();
        if (tenantId == null) {
            return;
        }
        BoundSql boundSql = ms.getBoundSql(parameter);
        String originalSql = boundSql.getSql();
        try {
            if (originalSql.trim().toUpperCase().startsWith("UPDATE")) {
                Update update = (Update) CCJSqlParserUtil.parse(originalSql);
                String tableName = update.getTable().getName();
                if (!isTenantTable(tableName)) {
                    return;
                }
                Expression tenantCondition = createTenantCondition(tenantId);
                Expression where = update.getWhere();
                if (where == null) {
                    update.setWhere(tenantCondition);
                } else {
                    update.setWhere(new AndExpression(where, tenantCondition));
                }
                reflectSetSql(boundSql, update.toString());
                log.debug("[租户拦截] UPDATE 注入 tenant_id: {}, table: {}", tenantId, tableName);
            } else if (originalSql.trim().toUpperCase().startsWith("DELETE")) {
                Delete delete = (Delete) CCJSqlParserUtil.parse(originalSql);
                String tableName = delete.getTable().getName();
                if (!isTenantTable(tableName)) {
                    return;
                }
                Expression tenantCondition = createTenantCondition(tenantId);
                Expression where = delete.getWhere();
                if (where == null) {
                    delete.setWhere(tenantCondition);
                } else {
                    delete.setWhere(new AndExpression(where, tenantCondition));
                }
                reflectSetSql(boundSql, delete.toString());
                log.debug("[租户拦截] DELETE 注入 tenant_id: {}, table: {}", tenantId, tableName);
            }
        } catch (Exception e) {
            log.warn("[租户拦截] SQL 解析失败，跳过注入: {}", originalSql);
        }
    }

    /**
     * 拦截 INSERT 语句，自动填充 tenant_id
     * 在 StatementHandler.prepare 之前执行
     */
    @Override
    public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
        if (!TenantConfig.isEnabled()) {
            return;
        }
        String tenantId = TenantContext.getCurrentTenantId();
        if (tenantId == null) {
            return;
        }
        try {
            BoundSql boundSql = sh.getBoundSql();
            String originalSql = boundSql.getSql();
            if (originalSql == null || !originalSql.trim().toUpperCase().startsWith("INSERT")) {
                return;
            }
            Insert insert = (Insert) CCJSqlParserUtil.parse(originalSql);
            String tableName = insert.getTable().getName();
            if (!isTenantTable(tableName)) {
                return;
            }
            boolean hasTenantId = insert.getColumns().stream()
                    .anyMatch(col -> col.getColumnName().equalsIgnoreCase("tenant_id"));
            if (!hasTenantId) {
                insert.getColumns().add(new Column("tenant_id"));
                insert.getValues().addExpressions(new StringValue(tenantId));
                reflectSetSql(boundSql, insert.toString());
                log.debug("[租户拦截] INSERT 自动填充 tenant_id: {}, table: {}", tenantId, tableName);
            }
        } catch (Exception e) {
            log.warn("[租户拦截] INSERT 处理失败: {}", e.getMessage());
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 判断表是否需要租户隔离（在 @TenantTable 列表中且不在白名单中）
     */
    private boolean isTenantTable(String tableName) {
        if (tableName == null) {
            return false;
        }
        String cleanName = tableName.toLowerCase().replace("`", "");
        // 必须在 tenantTables 中，且不在白名单中
        return tenantTables.contains(cleanName) && !whiteListTables.contains(cleanName);
    }

    /**
     * 从 PlainSelect 中提取表名
     */
    private String extractTableName(PlainSelect plainSelect) {
        if (plainSelect.getFromItem() instanceof Table) {
            return ((Table) plainSelect.getFromItem()).getName();
        }
        return null;
    }

    /**
     * 创建租户条件表达式：tenant_id = 'xxx'
     */
    private Expression createTenantCondition(String tenantId) {
        EqualsTo equalsTo = new EqualsTo();
        equalsTo.setLeftExpression(new Column("tenant_id"));
        equalsTo.setRightExpression(new StringValue(tenantId));
        return equalsTo;
    }

    /**
     * 反射修改 BoundSql 中的 SQL 字符串
     */
    private void reflectSetSql(BoundSql boundSql, String newSql) {
        try {
            java.lang.reflect.Field sqlField = BoundSql.class.getDeclaredField("sql");
            sqlField.setAccessible(true);
            sqlField.set(boundSql, newSql);
        } catch (Exception e) {
            log.error("[租户拦截] 反射修改 SQL 失败", e);
        }
    }
}

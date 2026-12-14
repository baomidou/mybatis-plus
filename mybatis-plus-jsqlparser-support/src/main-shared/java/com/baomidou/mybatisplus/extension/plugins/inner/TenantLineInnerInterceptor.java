/*
 * Copyright (c) 2011-2025, baomidou (jobob@qq.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.baomidou.mybatisplus.extension.plugins.inner;

import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import com.baomidou.mybatisplus.core.toolkit.*;
import com.baomidou.mybatisplus.extension.parser.JsqlParserAdapter;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.toolkit.PropertyMapper;
import lombok.*;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.*;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;

/**
 * @author hubin
 * @since 3.4.0
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@SuppressWarnings({"rawtypes"})
public class TenantLineInnerInterceptor extends BaseMultiTableInnerInterceptor implements InnerInterceptor {

    private static final String TENANT_LINE_ALREADY_PARSED = "_MP_TENANT_LINE_ALREADY_PARSED";
    private TenantLineHandler tenantLineHandler;

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
            ResultHandler resultHandler, BoundSql boundSql) throws SQLException {
        applySelectTenantLine(ms.getId(), boundSql);
    }

    @Override
    public void beforeQueryCursor(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
            BoundSql boundSql) {
        applySelectTenantLine(ms.getId(), boundSql);
    }

    /**
     * 应用查询的租户过滤，并记录处理状态供语句准备阶段读取。
     */
    private void applySelectTenantLine(String statementId, BoundSql boundSql) {
        if (InterceptorIgnoreHelper.willIgnoreTenantLine(statementId)) {
            boundSql.setAdditionalParameter(TENANT_LINE_ALREADY_PARSED, false);
            return;
        }
        PluginUtils.MPBoundSql mpBs = PluginUtils.mpBoundSql(boundSql);
        mpBs.sql(parserSingle(mpBs.sql(), null));
        boundSql.setAdditionalParameter(TENANT_LINE_ALREADY_PARSED, true);
    }

    @Override
    public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
        PluginUtils.MPStatementHandler mpSh = PluginUtils.mpStatementHandler(sh);
        BoundSql boundSql = mpSh.boundSql();
        if (boundSql.hasAdditionalParameter(TENANT_LINE_ALREADY_PARSED)) {
            return;
        }
        MappedStatement ms = mpSh.mappedStatement();
        if (ms.getSqlCommandType() == SqlCommandType.SELECT) {
            applySelectTenantLine(ms.getId(), boundSql);
        } else if (!InterceptorIgnoreHelper.willIgnoreTenantLine(ms.getId())) {
            PluginUtils.MPBoundSql mpBs = mpSh.mPBoundSql();
            mpBs.sql(parserMulti(mpBs.sql(), null));
        }
    }

    /**
     * 递归应用 SELECT 及其子查询的租户过滤。
     */
    @Override
    protected void processSelect(Select select, int index, String sql, Object context) {
        processSelectBody(select, context);
    }

    /**
     * 按配置补齐目标租户列和值，并过滤 INSERT 中读取的来源表。
     */
    @Override
    protected void processInsert(Insert insert, int index, String sql, Object context) {
        String tableName = insert.getTable().getName();
        if (tenantLineHandler.ignoreTable(tableName)) {
            // 过滤退出执行
            return;
        }
        List<Column> columns = insert.getColumns();
        String tenantIdColumn = tenantLineHandler.getTenantIdColumn();
        boolean appendTenant = CollectionUtils.isNotEmpty(columns)
                && !tenantLineHandler.ignoreInsert(columns, tenantIdColumn);
        Select select = insert.getSelect();
        if (appendTenant) {
            columns.add(new Column(tenantIdColumn));
        }
        if (select instanceof Values) {
            ExpressionList<Expression> expressions = (ExpressionList<Expression>) ((Values) select).getExpressions();
            if (CollectionUtils.isNotEmpty(expressions)) {
                expressions.forEach(expression -> processSelectExpression(expression, context));
            }
            if (appendTenant && !tenantLineHandler.ignoreTable(tableName)) {
                appendTenantValues(expressions, tenantLineHandler.getTenantId());
            }
        } else if (select != null) {
            if (appendTenant) {
                processInsertSelect(select, context);
            } else {
                processSelectBody(select, context);
            }
        } else if (appendTenant) {
            throw ExceptionUtils
                    .mpe("Failed to process multiple-table update, please exclude the tableName or statementId");
        }
        JsqlParserAdapter
                .processWithItemsList(insert.getWithItemsList(), withItem -> processSelectBody(withItem, context));
        List<UpdateSet> duplicateUpdateSets = insert.getDuplicateUpdateSets();
        if (CollectionUtils.isNotEmpty(duplicateUpdateSets)) {
            processUpdateSetSubSelect(duplicateUpdateSets, context);
            if (appendTenant && !tenantLineHandler.ignoreTable(tableName)) {
                duplicateUpdateSets.add(new UpdateSet(new Column(tenantIdColumn), tenantLineHandler.getTenantId()));
            }
        }
    }

    /**
     * 为 VALUES 的每一行追加租户值。例如目标列补上 {@code tenant_id} 后，将 {@code VALUES (10), (20)} 改为 {@code VALUES (10, 1), (20, 1)}。
     */
    private void appendTenantValues(ExpressionList<Expression> expressions, Expression tenantId) {
        if (expressions instanceof ParenthesedExpressionList || expressions.isEmpty()) {
            expressions.add(tenantId);
            return;
        }
        for (int i = 0; i < expressions.size(); i++) {
            Expression row = expressions.get(i);
            if (row instanceof ParenthesedExpressionList) {
                ((ParenthesedExpressionList<Expression>) row).add(tenantId);
            } else if (row instanceof ParenthesedSelect) {
                // 4.9 至 5.2 将单列子查询的行括号解析为外层 ParenthesedSelect。
                expressions.set(i, new ParenthesedExpressionList<>(((ParenthesedSelect) row).getSelect(), tenantId));
            } else if (JsqlParserAdapter.isParenthesized(row)) {
                expressions.set(i, new ParenthesedExpressionList<>(JsqlParserAdapter.unwrap(row), tenantId));
            } else {
                expressions.add(tenantId);
                return;
            }
        }
    }

    /**
     * 过滤 UPDATE 的来源子查询，再为目标表追加租户条件。
     */
    @Override
    protected void processUpdate(Update update, int index, String sql, Object context) {
        final Table table = update.getTable();
        if (tenantLineHandler.ignoreTable(table.getName())) {
            // 过滤退出执行
            return;
        }
        processUpdateSubSelect(update, context);
        update.setWhere(this.andExpression(table, update.getWhere(), context));
    }

    /**
     * 过滤 DELETE 的来源子查询，再为目标表追加租户条件。
     */
    @Override
    protected void processDelete(Delete delete, int index, String sql, Object context) {
        if (tenantLineHandler.ignoreTable(delete.getTable().getName())) {
            // 过滤退出执行
            return;
        }
        processDeleteSubSelect(delete, context);
        delete.setWhere(this.andExpression(delete.getTable(), delete.getWhere(), context));
    }

    /**
     * 判断查询是否包含 JOIN 并显式投影列。此时使用租户值可避免未限定的租户列引用产生歧义。
     */
    private boolean isJoinedProjection(PlainSelect select) {
        List<SelectItem<?>> items = select.getSelectItems();
        return CollectionUtils.isNotEmpty(select.getJoins())
                && !(items.size() == 1 && items.get(0).getExpression() instanceof AllColumns);
    }

    /**
     * 先在 SELECT 列表中补齐目标租户列所需的值，再给来源表加租户过滤。例如 {@code INSERT INTO dst (id) SELECT id FROM src} 的来源查询改写为
     * {@code SELECT id, tenant_id FROM src WHERE tenant_id = 1}。
     *
     * @param selectBody 插入数据的来源查询
     * @param context SQL 改写上下文，传给查询遍历及其扩展方法
     */
    protected void processInsertSelect(Select selectBody, final Object context) {
        appendInsertSelectItem(selectBody, false);
        processSelectBody(selectBody, context);
    }

    /**
     * 为各 SELECT 分支追加租户列或租户值。派生表追加租户值时使用 {@code 1 AS tenant_id} 这样的投影， 供外层 SELECT 通过 {@code tenant_id} 引用。
     */
    private void appendInsertSelectItem(Select selectBody, boolean derivedTable) {
        if (selectBody instanceof PlainSelect) {
            PlainSelect plainSelect = (PlainSelect) selectBody;
            FromItem fromItem = plainSelect.getFromItem();
            if (isJoinedProjection(plainSelect) || !(fromItem instanceof Table || fromItem instanceof Select)) {
                // 外层 SELECT 通过租户列名引用派生表的投影。
                Alias alias = derivedTable ? new Alias(tenantLineHandler.getTenantIdColumn()) : null;
                plainSelect.addSelectItems(new SelectItem<>(tenantLineHandler.getTenantId(), alias));
            } else {
                appendSelectItem(plainSelect.getSelectItems());
                if (fromItem instanceof Select) {
                    appendInsertSelectItem((Select) fromItem, true);
                }
            }
        } else if (selectBody instanceof ParenthesedSelect) {
            appendInsertSelectItem(((ParenthesedSelect) selectBody).getSelect(), derivedTable);
        } else if (selectBody instanceof SetOperationList) {
            List<Select> selects = ((SetOperationList) selectBody).getSelects();
            if (CollectionUtils.isNotEmpty(selects)) {
                selects.forEach(select -> appendInsertSelectItem(select, derivedTable));
            }
        }
    }

    /**
     * 在显式投影中追加租户列。单独使用通配符时沿用原投影。
     *
     * @param selectItems 来源查询的投影项
     */
    protected void appendSelectItem(List<SelectItem<?>> selectItems) {
        if (CollectionUtils.isEmpty(selectItems)) {
            return;
        }
        if (selectItems.size() == 1) {
            SelectItem item = selectItems.get(0);
            Expression expression = item.getExpression();
            if (expression instanceof AllColumns) {
                return;
            }
        }
        selectItems.add(new SelectItem<>(new Column(tenantLineHandler.getTenantIdColumn())));
    }

    /**
     * 构建租户列引用。表有别名时使用该别名限定列名。
     *
     * @param table 租户条件所属的表
     * @return 租户列引用
     */
    protected Column getAliasColumn(Table table) {
        StringBuilder column = new StringBuilder();
        if (table.getAlias() != null) {
            column.append(table.getAlias().getName()).append(StringPool.DOT);
        }
        column.append(tenantLineHandler.getTenantIdColumn());
        return new Column(column.toString());
    }

    @Override
    public void setProperties(Properties properties) {
        PropertyMapper.newInstance(properties)
                .whenNotBlank("tenantLineHandler", ClassUtils::newInstance, this::setTenantLineHandler);
    }

    /**
     * 为参与租户过滤的表生成租户等值条件。
     *
     * @param table 待过滤的表
     * @param where 原 WHERE 或 ON 条件，生成租户条件时不使用
     * @param context SQL 改写上下文，生成租户条件时不使用
     * @return 租户等值条件。表被忽略时返回 {@code null}
     */
    @Override
    public Expression buildTableExpression(final Table table, final Expression where, final Object context) {
        if (tenantLineHandler.ignoreTable(table.getName())) {
            return null;
        }
        return new EqualsTo(getAliasColumn(table), tenantLineHandler.getTenantId());
    }
}

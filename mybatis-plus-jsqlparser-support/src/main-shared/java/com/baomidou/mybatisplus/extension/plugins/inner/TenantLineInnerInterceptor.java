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

    @Override
    protected void processSelect(Select select, int index, String sql, Object obj) {
        processSelectBody(select, (String) obj);
    }

    @Override
    protected void processInsert(Insert insert, int index, String sql, Object obj) {
        if (tenantLineHandler.ignoreTable(insert.getTable().getName())) {
            // 过滤退出执行
            return;
        }
        List<Column> columns = insert.getColumns();
        String tenantIdColumn = tenantLineHandler.getTenantIdColumn();
        boolean appendTenant = CollectionUtils.isNotEmpty(columns)
                && !tenantLineHandler.ignoreInsert(columns, tenantIdColumn);
        Expression tenantId = appendTenant ? tenantLineHandler.getTenantId() : null;
        if (appendTenant) {
            columns.add(new Column(tenantIdColumn));
        }
        String whereSegment = (String) obj;
        JsqlParserAdapter
                .processWithItemsList(insert.getWithItemsList(), withItem -> processSelectBody(withItem, whereSegment));
        List<UpdateSet> duplicateUpdateSets = insert.getDuplicateUpdateSets();
        if (CollectionUtils.isNotEmpty(duplicateUpdateSets)) {
            duplicateUpdateSets
                    .forEach(set -> set.getValues().forEach(ex -> processSelectExpression(ex, whereSegment)));
            if (appendTenant) {
                duplicateUpdateSets.add(new UpdateSet(new Column(tenantIdColumn), tenantId));
            }
        }
        Select select = insert.getSelect();
        if (select instanceof Values) {
            ExpressionList<Expression> expressions = (ExpressionList<Expression>) ((Values) select).getExpressions();
            if (CollectionUtils.isNotEmpty(expressions)) {
                expressions.forEach(expression -> processSelectExpression(expression, whereSegment));
            }
            if (appendTenant) {
                appendTenantValues(expressions, tenantId);
            }
        } else if (select != null) {
            if (appendTenant) {
                processInsertSelect(select, whereSegment, tenantId);
            } else {
                processSelectBody(select, whereSegment);
            }
        } else if (appendTenant) {
            throw ExceptionUtils
                    .mpe("Failed to process multiple-table update, please exclude the tableName or statementId");
        }
    }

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
     * update 语句处理
     */
    @Override
    protected void processUpdate(Update update, int index, String sql, Object obj) {
        final Table table = update.getTable();
        if (tenantLineHandler.ignoreTable(table.getName())) {
            // 过滤退出执行
            return;
        }
        JsqlParserAdapter
                .processWithItemsList(update.getWithItemsList(), withItem -> processSelectBody(withItem, (String) obj));
        List<UpdateSet> sets = update.getUpdateSets();
        if (!CollectionUtils.isEmpty(sets)) {
            sets.forEach(us -> us.getValues().forEach(ex -> {
                processSelectExpression(ex, (String) obj);
            }));
        }
        processSelectExpression(update.getWhere(), (String) obj);
        update.setWhere(this.andExpression(table, update.getWhere(), (String) obj));
    }

    /**
     * delete 语句处理
     */
    @Override
    protected void processDelete(Delete delete, int index, String sql, Object obj) {
        if (tenantLineHandler.ignoreTable(delete.getTable().getName())) {
            // 过滤退出执行
            return;
        }
        JsqlParserAdapter
                .processWithItemsList(delete.getWithItemsList(), withItem -> processSelectBody(withItem, (String) obj));
        processSelectExpression(delete.getWhere(), (String) obj);
        delete.setWhere(this.andExpression(delete.getTable(), delete.getWhere(), (String) obj));
    }

    private boolean isJoinedProjection(PlainSelect select) {
        List<SelectItem<?>> items = select.getSelectItems();
        return CollectionUtils.isNotEmpty(select.getJoins())
                && !(items.size() == 1 && items.get(0).getExpression() instanceof AllColumns);
    }

    /**
     * 处理 insert into select
     * <p>
     * 进入这里表示需要 insert 的表启用了多租户,则 select 的表都启动了
     *
     * @param selectBody SelectBody
     */
    protected void processInsertSelect(Select selectBody, final String whereSegment) {
        processInsertSelect(selectBody, whereSegment, null);
    }

    private void processInsertSelect(Select selectBody, final String whereSegment, Expression tenantId) {
        processSelectBody(selectBody, whereSegment);
        appendInsertSelectItem(selectBody, tenantId);
    }

    private void appendInsertSelectItem(Select selectBody, Expression tenantId) {
        if (selectBody instanceof PlainSelect) {
            PlainSelect plainSelect = (PlainSelect) selectBody;
            FromItem fromItem = plainSelect.getFromItem();
            if (isJoinedProjection(plainSelect) || !(fromItem instanceof Table || fromItem instanceof Select)) {
                plainSelect.addSelectItems(
                        new SelectItem<>(tenantId != null ? tenantId : tenantLineHandler.getTenantId()));
            } else {
                appendSelectItem(plainSelect.getSelectItems());
                if (fromItem instanceof Select) {
                    appendInsertSelectItem((Select) fromItem, tenantId);
                }
            }
        } else if (selectBody instanceof ParenthesedSelect) {
            appendInsertSelectItem(((ParenthesedSelect) selectBody).getSelect(), tenantId);
        } else if (selectBody instanceof SetOperationList) {
            List<Select> selects = ((SetOperationList) selectBody).getSelects();
            if (CollectionUtils.isNotEmpty(selects)) {
                selects.forEach(select -> appendInsertSelectItem(select, tenantId));
            }
        }
    }

    /**
     * 追加 SelectItem
     *
     * @param selectItems SelectItem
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
     * 租户字段别名设置
     * <p>
     * tenantId 或 tableAlias.tenantId
     * </p>
     *
     * @param table 表对象
     * @return 字段
     */
    protected Column getAliasColumn(Table table) {
        StringBuilder column = new StringBuilder();
        // todo 该起别名就要起别名,禁止修改此处逻辑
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
     * 构建租户条件表达式
     *
     * @param table 表对象
     * @param where 当前where条件
     * @param whereSegment 所属Mapper对象全路径（在原租户拦截器功能中，这个参数并不需要参与相关判断）
     * @return 租户条件表达式
     * @see BaseMultiTableInnerInterceptor#buildTableExpression(Table, Expression, String)
     */
    @Override
    public Expression buildTableExpression(final Table table, final Expression where, final String whereSegment) {
        if (tenantLineHandler.ignoreTable(table.getName())) {
            return null;
        }
        return new EqualsTo(getAliasColumn(table), tenantLineHandler.getTenantId());
    }
}

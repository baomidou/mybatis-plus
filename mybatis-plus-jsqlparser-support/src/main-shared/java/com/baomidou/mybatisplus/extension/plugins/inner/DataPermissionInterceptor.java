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
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.parser.JsqlParserAdapter;
import com.baomidou.mybatisplus.extension.plugins.handler.DataPermissionHandler;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * 数据权限处理器
 *
 * @author hubin
 * @since 3.5.2
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@SuppressWarnings({"rawtypes"})
public class DataPermissionInterceptor extends BaseMultiTableInnerInterceptor implements InnerInterceptor {

    private static final String DATA_PERMISSION_ALREADY_PARSED = "_MP_DATA_PERMISSION_ALREADY_PARSED";

    private DataPermissionHandler dataPermissionHandler;

    @SuppressWarnings("RedundantThrows")
    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
            ResultHandler resultHandler, BoundSql boundSql) throws SQLException {
        applySelectPermission(ms.getId(), boundSql);
    }

    @Override
    public void beforeQueryCursor(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
            BoundSql boundSql) {
        applySelectPermission(ms.getId(), boundSql);
    }

    private void applySelectPermission(String statementId, BoundSql boundSql) {
        if (InterceptorIgnoreHelper.willIgnoreDataPermission(statementId)) {
            // 自动 count 复制该标记，继承主查询的忽略决定。
            boundSql.setAdditionalParameter(DATA_PERMISSION_ALREADY_PARSED, false);
            return;
        }
        PluginUtils.MPBoundSql mpBs = PluginUtils.mpBoundSql(boundSql);
        mpBs.sql(parserSingle(mpBs.sql(), statementId));
        boundSql.setAdditionalParameter(DATA_PERMISSION_ALREADY_PARSED, true);
    }

    @Override
    public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
        PluginUtils.MPStatementHandler mpSh = PluginUtils.mpStatementHandler(sh);
        MappedStatement ms = mpSh.mappedStatement();
        SqlCommandType sct = ms.getSqlCommandType();
        if (sct == SqlCommandType.UPDATE || sct == SqlCommandType.DELETE) {
            if (InterceptorIgnoreHelper.willIgnoreDataPermission(ms.getId())) {
                return;
            }
            PluginUtils.MPBoundSql mpBs = mpSh.mPBoundSql();
            mpBs.sql(parserMulti(mpBs.sql(), ms.getId()));
        } else if (sct == SqlCommandType.SELECT) {
            BoundSql boundSql = mpSh.boundSql();
            if (!boundSql.hasAdditionalParameter(DATA_PERMISSION_ALREADY_PARSED)) {
                applySelectPermission(ms.getId(), boundSql);
            }
        }
    }

    @Override
    protected void processSelect(Select select, int index, String sql, Object context) {
        if (dataPermissionHandler != null) {
            processSelectBody(select, context);
        }
    }

    /**
     * update 语句处理
     */
    @Override
    protected void processUpdate(Update update, int index, String sql, Object context) {
        if (dataPermissionHandler != null) {
            JsqlParserAdapter
                    .processWithItemsList(update.getWithItemsList(), withItem -> processSelectBody(withItem, context));
            if (update.getUpdateSets() != null) {
                update.getUpdateSets()
                        .forEach(set -> set.getValues().forEach(value -> processSelectExpression(value, context)));
            }
            processSelectExpression(update.getWhere(), context);
        }
        final Expression sqlSegment = getUpdateOrDeleteExpression(update.getTable(), update.getWhere(), context);
        if (null != sqlSegment) {
            update.setWhere(sqlSegment);
        }
    }

    /**
     * delete 语句处理
     */
    @Override
    protected void processDelete(Delete delete, int index, String sql, Object context) {
        if (dataPermissionHandler != null) {
            JsqlParserAdapter
                    .processWithItemsList(delete.getWithItemsList(), withItem -> processSelectBody(withItem, context));
            processSelectExpression(delete.getWhere(), context);
        }
        final Expression sqlSegment = getUpdateOrDeleteExpression(delete.getTable(), delete.getWhere(), context);
        if (null != sqlSegment) {
            delete.setWhere(sqlSegment);
        }
    }

    protected Expression getUpdateOrDeleteExpression(final Table table, final Expression where, final Object context) {
        return dataPermissionHandler == null ? null : andExpression(table, where, context);
    }

    /**
     * {@inheritDoc}
     *
     * @param context Mapper 语句 ID（String）
     */
    @Override
    public Expression buildTableExpression(final Table table, final Expression where, final Object context) {
        if (dataPermissionHandler == null) {
            return null;
        }
        return dataPermissionHandler.getSqlSegment(table, where, (String) context);
    }
}

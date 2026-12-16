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

import com.baomidou.mybatisplus.annotation.IEnum;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.handlers.MybatisEnumTypeHandler;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.parser.JsqlParserAdapter;
import com.baomidou.mybatisplus.extension.parser.JsqlParserGlobal;
import com.baomidou.mybatisplus.extension.toolkit.SqlParserUtils;
import lombok.Data;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.AllColumns;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.select.Values;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.scripting.defaults.DefaultParameterHandler;
import org.apache.ibatis.session.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <p>
 * 数据变动记录插件 <br>
 * 默认会生成一条log，格式： <br>
 * ----------------------INSERT LOG------------------------------
 * </p>
 * <p>
 * { <br>
 * "tableName": "h2user", <br>
 * "operation": "insert", <br>
 * "recordStatus": "true", <br>
 * "changedData": [ <br>
 * { <br>
 * "LAST_UPDATED_DT": "null->2022-08-22 18:49:16.512", <br>
 * "TEST_ID": "null->1561666810058739714", <br>
 * "AGE": "null->THREE" <br>
 * } <br>
 * ], <br>
 * "cost(ms)": 0 <br>
 * }
 * </p>
 * <p>
 * * ----------------------UPDATE LOG------------------------------
 * <p>
 * { <br>
 * "tableName": "h2user", <br>
 * "operation": "update", <br>
 * "recordStatus": "true", <br>
 * "changedData": [ <br>
 * { <br>
 * "TEST_ID": "102", <br>
 * "AGE": "2->THREE", <br>
 * "FIRSTNAME": "DOU.HAO->{\"json\":\"abc\"}", <br>
 * "LAST_UPDATED_DT": "null->2022-08-22 18:49:16.512" <br>
 * } <br>
 * ], <br>
 * "cost(ms)": 0 <br>
 * }
 * </p>
 *
 * @author yuxiaobin
 * @deprecated 3.5.10 问题太多,计划移除
 * @since 2022-8-21
 */
@Deprecated
public class DataChangeRecorderInnerInterceptor implements InnerInterceptor {

    protected final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final Map<String, Set<String>> ignoredTableColumns = new ConcurrentHashMap<>();
    private final Set<String> ignoreAllColumns = new HashSet<>();//全部表的这些字段名，INSERT/UPDATE都忽略，delete暂时保留
    //批量更新上限, 默认一次最多1000条
    private int BATCH_UPDATE_LIMIT = 1000;
    private boolean batchUpdateLimitationOpened = false;
    private final Map<String, Integer> BATCH_UPDATE_LIMIT_MAP = new ConcurrentHashMap<>();//表名->批量更新上限

    @Override
    public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
        PluginUtils.MPStatementHandler mpSh = PluginUtils.mpStatementHandler(sh);
        MappedStatement ms = mpSh.mappedStatement();
        final BoundSql boundSql = mpSh.boundSql();
        SqlCommandType sct = ms.getSqlCommandType();
        if (sct == SqlCommandType.INSERT || sct == SqlCommandType.UPDATE || sct == SqlCommandType.DELETE) {
            PluginUtils.MPBoundSql mpBs = mpSh.mPBoundSql();
            OperationResult operationResult;
            long startTs = System.currentTimeMillis();
            try {
                Statement statement = JsqlParserGlobal.parse(mpBs.sql());
                if (statement instanceof Insert) {
                    operationResult = processInsert((Insert) statement, boundSql);
                } else if (statement instanceof Update) {
                    operationResult = processUpdate((Update) statement, ms, boundSql, connection);
                } else if (statement instanceof Delete) {
                    operationResult = processDelete((Delete) statement, ms, boundSql, connection);
                } else {
                    logger.info("other operation sql={}", mpBs.sql());
                    return;
                }
            } catch (Exception e) {
                if (e instanceof DataUpdateLimitationException) {
                    throw (DataUpdateLimitationException) e;
                }
                logger.error("Unexpected error for mappedStatement={}, sql={}", ms.getId(), mpBs.sql(), e);
                return;
            }
            long costThis = System.currentTimeMillis() - startTs;
            if (operationResult != null) {
                operationResult.setCost(costThis);
                dealOperationResult(operationResult);
            }
        }
    }

    /**
     * 处理数据更新结果，默认打印
     *
     * @param operationResult
     */
    protected void dealOperationResult(OperationResult operationResult) {
        logger.info("{}", operationResult);
    }

    /**
     * 记录 SQL 准备写入的值。多行 VALUES 按 SQL 中的行顺序分别生成记录。
     */
    public OperationResult processInsert(Insert insertStmt, BoundSql boundSql) {
        String operation = SqlCommandType.INSERT.name().toLowerCase(Locale.ROOT);
        Table table = insertStmt.getTable();
        String tableName = SqlParserUtils.removeWrapperSymbol(table.getName());
        Optional<OperationResult> optionalOperationResult = ignoredTableColumns(tableName, operation);
        if (optionalOperationResult.isPresent()) {
            return optionalOperationResult.get();
        }
        OperationResult result = new OperationResult();
        result.setOperation(operation);
        result.setTableName(tableName);
        // 首行继续经过原有的 protected 扩展点。
        Map<String, Object> firstRow = getUpdatedColumnDatas(tableName, boundSql, insertStmt);
        if (firstRow.isEmpty()) {
            return result;
        }
        List<DataChangedRecord> records = new ArrayList<>();
        records.add(buildInsertedRecord(tableName, firstRow));
        ExpressionList<?> values = getInsertValues(insertStmt);
        if (values != null && !(values instanceof ParenthesedExpressionList)) {
            for (int row = 1; row < values.size(); row++) {
                Map<String, Object> columnValues = getInsertRowValues(insertStmt.getColumns(), values, row, boundSql);
                if (columnValues.isEmpty()) {
                    return result;
                }
                records.add(buildInsertedRecord(tableName, columnValues));
            }
        }
        result.setRecordStatus(true);
        result.buildDataStr(records);
        return result;
    }

    /**
     * 在 UPDATE 执行前回查旧行，再与 SET 中提取的值或审计表达式比对。 无法可靠确认旧行时，返回审计失败的结果。
     */
    public OperationResult processUpdate(Update updateStmt, MappedStatement mappedStatement, BoundSql boundSql,
            Connection connection) {
        Expression where = updateStmt.getWhere();
        PlainSelect selectBody = new PlainSelect();
        Table table = updateStmt.getTable();
        String tableName = SqlParserUtils.removeWrapperSymbol(table.getName());
        String operation = SqlCommandType.UPDATE.name().toLowerCase(Locale.ROOT);
        Optional<OperationResult> optionalOperationResult = ignoredTableColumns(tableName, operation);
        if (optionalOperationResult.isPresent()) {
            return optionalOperationResult.get();
        }
        OperationResult result = new OperationResult();
        result.setOperation(operation);
        result.setTableName(tableName);
        // 回查基于单个目标表，无法还原这些结构对受影响行的限制。
        boolean multiTable = CollectionUtils.isNotEmpty(updateStmt.getStartJoins())
                || CollectionUtils.isNotEmpty(updateStmt.getJoins()) || updateStmt.getFromItem() != null;
        boolean unsupportedAudit = multiTable || CollectionUtils.isNotEmpty(updateStmt.getWithItemsList());
        if (unsupportedAudit) {
            logger.warn("Cannot identify the rows affected by update mappedStatement={}", mappedStatement.getId());
            // 丢弃关联条件会放大命中范围。仅带 WITH 的单表语句保留原有上限检查。
            if (multiTable || !batchUpdateLimitationOpened) {
                return result;
            }
        }
        selectBody.setFromItem(table);
        List<Column> updateColumns = new ArrayList<>();
        for (UpdateSet updateSet : updateStmt.getUpdateSets()) {
            updateColumns.addAll(updateSet.getColumns());
        }
        Columns2SelectItemsResult buildColumns2SelectItems = buildColumns2SelectItems(tableName, updateColumns);
        selectBody.setSelectItems(buildColumns2SelectItems.getSelectItems());
        selectBody.setWhere(where);
        if (!unsupportedAudit) {
            selectBody.setOrderByElements(updateStmt.getOrderByElements());
            selectBody.setLimit(updateStmt.getLimit());
        }
        BoundSql boundSql4Select = buildSelectBoundSql(selectBody, mappedStatement, boundSql);
        if (boundSql4Select == null) {
            return result;
        }
        Map<String, Object> updatedColumnDatas = unsupportedAudit
                ? Collections.emptyMap()
                : getUpdatedColumnDatas(tableName, boundSql, updateStmt);
        OriginalDataObj originalData = buildOriginalObjectData(
                tableName, updatedColumnDatas, selectBody, buildColumns2SelectItems.getPk(), mappedStatement,
                boundSql4Select, connection);
        // 回查成功但没有命中行时记录空数组。回查失败时没有可用于比对的旧行。
        if (!unsupportedAudit && originalData != null) {
            result.setRecordStatus(true);
            result.buildDataStr(
                    originalData.isEmpty()
                            ? Collections.emptyList()
                            : compareAndGetUpdatedColumnDatas(tableName, originalData, updatedColumnDatas));
        }
        return result;
    }

    private BoundSql buildSelectBoundSql(PlainSelect selectBody, MappedStatement mappedStatement, BoundSql boundSql) {
        List<ParameterMapping> originalMappings = boundSql.getParameterMappings();
        List<ParameterMapping> selectMappings = new ArrayList<>();
        String selectSql;
        try {
            // 每个节点保留其在原 SQL 中的索引，回查只绑定实际输出到 SELECT 的参数。
            selectSql = JsqlParserAdapter.deparseSelect(selectBody, parameter -> {
                if (!hasParameterMapping(parameter, originalMappings)) {
                    throw new IllegalArgumentException("Invalid JDBC parameter index: " + parameter.getIndex());
                }
                selectMappings.add(originalMappings.get(parameter.getIndex() - 1));
            });
        } catch (IllegalArgumentException e) {
            logger.warn("Cannot bind audit query for mappedStatement={}", mappedStatement.getId(), e);
            return null;
        }
        return copySelectBoundSql(selectSql, selectMappings, mappedStatement, boundSql);
    }

    private BoundSql copySelectBoundSql(String selectSql, List<ParameterMapping> selectMappings,
            MappedStatement mappedStatement, BoundSql boundSql) {
        BoundSql boundSql4Select = new BoundSql(mappedStatement.getConfiguration(), selectSql, selectMappings,
                boundSql.getParameterObject());
        // 保留 foreach 和 bind 生成的附加参数，让回查沿用 MyBatis 的原始取值规则。
        PluginUtils.setAdditionalParameter(boundSql4Select, PluginUtils.mpBoundSql(boundSql).additionalParameters());
        return boundSql4Select;
    }

    private static String identifierKey(String identifier) {
        String name = SqlParserUtils.removeWrapperSymbol(identifier);
        return name == null ? "" : name.toUpperCase(Locale.ROOT);
    }

    private Optional<OperationResult> ignoredTableColumns(String table, String operation) {
        final Set<String> ignoredColumns = ignoredTableColumns.get(table.toUpperCase(Locale.ROOT));
        if (ignoredColumns != null) {
            if (ignoredColumns.stream().anyMatch("*"::equals)) {
                OperationResult result = new OperationResult();
                result.setOperation(operation);
                result.setTableName(table + ":*");
                result.setRecordStatus(false);
                return Optional.of(result);
            }
        }
        return Optional.empty();
    }

    private TableInfo getTableInfoByTableName(String tableName) {
        for (TableInfo tableInfo : TableInfoHelper.getTableInfos()) {
            if (tableName.equalsIgnoreCase(SqlParserUtils.removeWrapperSymbol(tableInfo.getTableName()))) {
                return tableInfo;
            }
        }
        return null;
    }

    /**
     * 按 SQL 中的目标列和赋值表达式取审计值。INSERT VALUES 返回首行，供现有扩展点处理。
     */
    protected Map<String, Object> getUpdatedColumnDatas(String tableName, BoundSql boundSql, Statement statement) {
        if (statement instanceof Update) {
            return getSetValues(((Update) statement).getUpdateSets(), boundSql);
        }
        if (statement instanceof Insert) {
            Insert insert = (Insert) statement;
            if (CollectionUtils.isNotEmpty(insert.getSetUpdateSets())) {
                return getSetValues(insert.getSetUpdateSets(), boundSql);
            }
            ExpressionList<?> values = getInsertValues(insert);
            if (values != null) {
                return getInsertRowValues(insert.getColumns(), values, 0, boundSql);
            }
        }
        return Collections.emptyMap();
    }

    /**
     * 有明确列顺序的 VALUES 可以按位置取值。无列名的 INSERT 无法从语法树确定列顺序。
     */
    private ExpressionList<?> getInsertValues(Insert insert) {
        if (CollectionUtils.isNotEmpty(insert.getColumns()) && insert.getSelect() instanceof Values) {
            return ((Values) insert.getSelect()).getExpressions();
        }
        return null;
    }

    /**
     * 将 VALUES 的一行与目标列配对。4.9 会把单列行表示为 Parenthesis。
     */
    private Map<String, Object> getInsertRowValues(List<Column> columns, ExpressionList<?> values, int row,
            BoundSql boundSql) {
        if (values.isEmpty()) {
            return Collections.emptyMap();
        }
        List<? extends Expression> rowValues;
        if (values instanceof ParenthesedExpressionList) {
            rowValues = values;
        } else {
            Expression expression = values.get(row);
            if (expression instanceof ExpressionList) {
                rowValues = (ExpressionList<?>) expression;
            } else if (JsqlParserAdapter.isParenthesized(expression)) {
                rowValues = Collections.singletonList(JsqlParserAdapter.unwrap(expression));
            } else {
                return Collections.emptyMap();
            }
        }
        Map<String, Object> columnValues = new HashMap<>();
        if (columns.size() == rowValues.size()) {
            collectColumnValues(columns, rowValues, boundSql, columnValues);
        }
        return columnValues;
    }

    /**
     * 逐项读取 UPDATE SET 或 INSERT SET 中的赋值。
     */
    private Map<String, Object> getSetValues(List<UpdateSet> sets, BoundSql boundSql) {
        Map<String, Object> columnValues = new HashMap<>();
        for (UpdateSet set : sets) {
            collectColumnValues(set.getColumns(), set.getValues(), boundSql, columnValues);
        }
        return columnValues;
    }

    /**
     * 按位置匹配目标列与赋值。直接赋值保留参数类型，其他表达式转换为审计文本。
     */
    private void collectColumnValues(List<Column> columns, List<? extends Expression> values, BoundSql boundSql,
            Map<String, Object> columnValues) {
        List<ParameterMapping> mappings = boundSql.getParameterMappings();
        for (int i = 0; i < values.size(); i++) {
            String columnName = identifierKey(columns.get(i).getColumnName());
            Expression expression = values.get(i);
            if (!(expression instanceof JdbcParameter)) {
                columnValues.put(columnName, renderAssignmentExpression(expression, boundSql, mappings));
                continue;
            }
            JdbcParameter parameter = (JdbcParameter) expression;
            if (hasParameterMapping(parameter, mappings)) {
                // 普通 JDBC 占位符在完整 SQL 中从 1 编号，MyBatis 的参数列表从 0 开始。
                ParameterMapping mapping = mappings.get(parameter.getIndex() - 1);
                columnValues.put(columnName, getAssignmentParameterValue(boundSql, mapping));
            }
        }
    }

    /**
     * 将复合表达式的已绑定参数渲染为审计文本。表达式的求值由数据库执行。
     */
    private String renderAssignmentExpression(Expression expression, BoundSql boundSql,
            List<ParameterMapping> mappings) {
        String sql = expression.toString();
        if (mappings.isEmpty() || sql.indexOf('?') < 0) {
            return sql;
        }
        // 仅生成审计文本，通过解析节点区分字面量中的问号和真正的占位符。
        return JsqlParserAdapter.deparseExpression(expression, parameter -> {
            if (!hasParameterMapping(parameter, mappings)) {
                // 无法确定参数位置时保留占位符，避免将未知值显示为 null。
                return parameter.toString();
            }
            return String.valueOf(readBoundParameter(boundSql, mappings.get(parameter.getIndex() - 1)));
        });
    }

    /**
     * 验证节点能否按位置映射到 MyBatis 参数。显式编号的 ?N 属于固定索引，不能当作解析顺序。
     */
    private boolean hasParameterMapping(JdbcParameter parameter, List<ParameterMapping> mappings) {
        Integer index = parameter.getIndex();
        return !parameter.isUseFixedIndex() && index != null && index > 0 && index <= mappings.size();
    }

    /**
     * 读取赋值表达式中的直接占位符，并兼容实体参数和 Wrapper 参数原有的枚举处理。
     */
    private Object getAssignmentParameterValue(BoundSql boundSql, ParameterMapping mapping) {
        Object value = readBoundParameter(boundSql, mapping);
        // Wrapper 别名可以自定义，使用生成参数的固定部分识别来源。
        boolean wrapperParameter = mapping.getProperty()
                .contains(Constants.WRAPPER_PARAM_MIDDLE + Constants.WRAPPER_PARAM);
        if (value instanceof IEnum) {
            Object enumValue = ((IEnum<?>) value).getValue();
            return wrapperParameter ? String.valueOf(enumValue) : enumValue;
        }
        return value instanceof Enum && !wrapperParameter ? getEnumValue((Enum<?>) value) : value;
    }

    /**
     * 读取 MyBatis 的原始入参，优先取动态 SQL 的附加参数，再处理标量或嵌套属性。
     */
    private Object readBoundParameter(BoundSql boundSql, ParameterMapping mapping) {
        String property = mapping.getProperty();
        Object parameterObject = boundSql.getParameterObject();
        if (boundSql.hasAdditionalParameter(property)) {
            return boundSql.getAdditionalParameter(property);
        }
        if (parameterObject == null || parameterObject instanceof UUID) {
            return parameterObject;
        }
        // INSERT 的扩展点没有 MappedStatement，从参数映射取得对应的 MyBatis 配置。
        Configuration configuration = (Configuration) PluginUtils.getMetaObject(mapping).getValue("configuration");
        if (configuration.getTypeHandlerRegistry().hasTypeHandler(parameterObject.getClass())) {
            return parameterObject;
        }
        return configuration.newMetaObject(parameterObject).getValue(property);
    }

    /**
     * INSERT 没有旧值，按原有格式生成一行 null 到新值的记录。
     */
    private DataChangedRecord buildInsertedRecord(String tableName, Map<String, Object> columnNameValMap) {
        Set<String> ignoredColumns = ignoredTableColumns.get(tableName.toUpperCase(Locale.ROOT));
        DataChangedRecord record = new DataChangedRecord();
        List<DataColumnChangeResult> updateColumns = new ArrayList<>(columnNameValMap.size());
        for (Map.Entry<String, Object> entry : columnNameValMap.entrySet()) {
            String columnName = entry.getKey();
            if ((ignoredColumns == null || !ignoredColumns.contains(columnName))
                    && !ignoreAllColumns.contains(columnName)) {
                updateColumns.add(DataColumnChangeResult.constrcutByUpdateVal(columnName, entry.getValue()));
            }
        }
        record.setUpdatedColumns(updateColumns);
        return record;
    }

    private List<DataChangedRecord> compareAndGetUpdatedColumnDatas(String tableName, OriginalDataObj originalDataObj,
            Map<String, Object> columnNameValMap) {
        Set<String> ignoredColumns = ignoredTableColumns.get(tableName.toUpperCase(Locale.ROOT));
        List<DataChangedRecord> originalDataList = originalDataObj.getOriginalDataObj();
        List<DataChangedRecord> updateDataList = new ArrayList<>(originalDataList.size());
        for (DataChangedRecord originalData : originalDataList) {
            if (originalData.hasUpdate(columnNameValMap, ignoredColumns, ignoreAllColumns)) {
                updateDataList.add(originalData);
            }
        }
        return updateDataList;
    }

    private Object getEnumValue(Enum enumVal) {
        Optional<String> enumValueFieldName = MybatisEnumTypeHandler.findEnumValueFieldName(enumVal.getClass());
        if (enumValueFieldName.isPresent()) {
            return SystemMetaObject.forObject(enumVal).getValue(enumValueFieldName.get());
        }
        return enumVal;

    }

    private String buildOriginalData(String tableName, MappedStatement mappedStatement, BoundSql boundSql,
            Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
            DefaultParameterHandler parameterHandler = new DefaultParameterHandler(mappedStatement,
                    boundSql.getParameterObject(), boundSql);
            parameterHandler.setParameters(statement);
            ResultSet resultSet = statement.executeQuery();
            final ResultSetMetaData metaData = resultSet.getMetaData();
            int columnCount = metaData.getColumnCount();
            StringBuilder sb = new StringBuilder("[");
            int count = 0;
            while (resultSet.next()) {
                ++count;
                if (checkTableBatchLimitExceeded(tableName, count)) {
                    logger.error(
                            "batch delete limit exceed: count={}, BATCH_UPDATE_LIMIT={}", count, BATCH_UPDATE_LIMIT);
                    throw DataUpdateLimitationException.DEFAULT;
                }
                if (count > 1) {
                    sb.append(',');
                }
                sb.append('{');
                for (int i = 1; i <= columnCount; ++i) {
                    if (i > 1) {
                        sb.append(',');
                    }
                    appendJsonString(sb, metaData.getColumnName(i));
                    sb.append(':');
                    Object value = resultSet.getObject(i);
                    if (value instanceof Clob) {
                        value = DataColumnChangeResult.convertClob((Clob) value);
                    }
                    appendJsonString(sb, String.valueOf(value));
                }
                sb.append('}');
            }
            sb.append("]");
            resultSet.close();
            return sb.toString();
        } catch (Exception e) {
            if (e instanceof DataUpdateLimitationException) {
                throw (DataUpdateLimitationException) e;
            }
            logger.error("try to get record tobe deleted for selectStmt={}", boundSql.getSql(), e);
            return "failed to get original data";
        }
    }

    private static void appendJsonString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"' || ch == '\\') {
                sb.append('\\').append(ch);
            } else if (ch < ' ') {
                sb.append(String.format("\\u%04x", (int) ch));
            } else {
                sb.append(ch);
            }
        }
        sb.append('"');
    }

    /**
     * 使用重建的 SQL 和参数回查旧行。查询失败返回 null，成功但没有命中行返回空结果。
     */
    private OriginalDataObj buildOriginalObjectData(String tableName, Map<String, Object> updatedColumnDatas,
            Select selectStmt, Column pk, MappedStatement mappedStatement, BoundSql boundSql, Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement(boundSql.getSql())) {
            DefaultParameterHandler parameterHandler = new DefaultParameterHandler(mappedStatement,
                    boundSql.getParameterObject(), boundSql);
            parameterHandler.setParameters(statement);
            ResultSet resultSet = statement.executeQuery();
            List<DataChangedRecord> originalObjectDatas = new LinkedList<>();
            int count = 0;

            while (resultSet.next()) {
                ++count;
                if (checkTableBatchLimitExceeded(tableName, count)) {
                    logger.error(
                            "batch update limit exceed: count={}, BATCH_UPDATE_LIMIT={}", count, BATCH_UPDATE_LIMIT);
                    throw DataUpdateLimitationException.DEFAULT;
                }
                originalObjectDatas.add(prepareOriginalDataObj(updatedColumnDatas, resultSet, pk));
            }
            OriginalDataObj result = new OriginalDataObj();
            result.setOriginalDataObj(originalObjectDatas);
            resultSet.close();
            return result;
        } catch (Exception e) {
            if (e instanceof DataUpdateLimitationException) {
                throw (DataUpdateLimitationException) e;
            }
            logger.error("try to get record tobe updated for selectStmt={}", selectStmt, e);
            return null;
        }
    }

    /**
     * 防止出现全表批量更新 <br>
     * 默认一次更新不超过1000条
     *
     * @param tableName
     * @param count
     * @return
     */
    private boolean checkTableBatchLimitExceeded(String tableName, int count) {
        if (!batchUpdateLimitationOpened) {
            return false;
        }
        String tableKey = tableName.toUpperCase(Locale.ROOT);
        Integer configuredLimit = BATCH_UPDATE_LIMIT_MAP.get(tableKey);
        int limit = configuredLimit == null ? BATCH_UPDATE_LIMIT : configuredLimit;
        if (count <= limit) {
            return false;
        }
        if (configuredLimit == null) {
            logger.error(
                    "batch update limit exceed for tableName={}, BATCH_UPDATE_LIMIT={}, count={}", tableKey, limit,
                    count);
        } else {
            logger.error(
                    "batch update limit exceed for configured tableName={}, BATCH_UPDATE_LIMIT={}, count={}", tableKey,
                    limit, count);
        }
        return true;
    }

    /**
     * get records : include related column with original data in DB
     *
     * @param resultSet
     * @param pk
     * @return
     * @throws SQLException
     */
    private DataChangedRecord prepareOriginalDataObj(Map<String, Object> updatedColumnDatas, ResultSet resultSet,
            Column pk) throws SQLException {
        final ResultSetMetaData metaData = resultSet.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<DataColumnChangeResult> originalColumnDatas = new LinkedList<>();
        DataColumnChangeResult pkval = null;
        for (int i = 1; i <= columnCount; ++i) {
            String columnName = identifierKey(metaData.getColumnName(i));
            DataColumnChangeResult col;
            Object updateVal = updatedColumnDatas.get(columnName);
            if (updateVal != null && !(updateVal instanceof Enum)
                    && updateVal.getClass().getName().startsWith("java.")) {
                col = DataColumnChangeResult
                        .constrcutByOriginalVal(columnName, resultSet.getObject(i, updateVal.getClass()));
            } else {
                col = DataColumnChangeResult.constrcutByOriginalVal(columnName, resultSet.getObject(i));
            }
            if (pk != null && columnName.equals(identifierKey(pk.getColumnName()))) {
                pkval = col;
            } else {
                originalColumnDatas.add(col);
            }
        }
        DataChangedRecord changedRecord = new DataChangedRecord();
        changedRecord.setOriginalColumnDatas(originalColumnDatas);
        if (pkval != null) {
            changedRecord.setPkColumnName(pkval.getColumnName());
            changedRecord.setPkColumnVal(pkval.getOriginalValue());
        }
        return changedRecord;
    }

    private Columns2SelectItemsResult buildColumns2SelectItems(String tableName, List<Column> columns) {
        if (columns == null || columns.isEmpty()) {
            return Columns2SelectItemsResult.build(Collections.singletonList(new SelectItem<>(new AllColumns())), 0);
        }
        List<SelectItem<?>> selectItems = new ArrayList<>(columns.size());
        for (Column column : columns) {
            selectItems.add(new SelectItem<>(column));
        }
        TableInfo tableInfo = getTableInfoByTableName(tableName);
        if (tableInfo == null || StringUtils.isBlank(tableInfo.getKeyColumn())) {
            return Columns2SelectItemsResult.build(selectItems, 0);
        }
        Column pk = new Column(tableInfo.getKeyColumn());
        selectItems.add(new SelectItem<>(pk));
        Columns2SelectItemsResult result = Columns2SelectItemsResult.build(selectItems, 1);
        result.setPk(pk);
        return result;
    }

    public OperationResult processDelete(Delete deleteStmt, MappedStatement mappedStatement, BoundSql boundSql,
            Connection connection) {
        Table table = deleteStmt.getTable();
        String tableName = SqlParserUtils.removeWrapperSymbol(table.getName());
        OperationResult result = new OperationResult();
        result.setOperation("delete");
        result.setTableName(tableName);
        boolean multiTable = CollectionUtils.isNotEmpty(deleteStmt.getJoins())
                || CollectionUtils.isNotEmpty(deleteStmt.getTables()) || hasUsingClause(deleteStmt);
        boolean unsupportedAudit = multiTable || CollectionUtils.isNotEmpty(deleteStmt.getWithItemsList());
        if (unsupportedAudit) {
            logger.warn("Cannot identify the rows affected by delete mappedStatement={}", mappedStatement.getId());
            // 丢弃关联条件会放大命中范围。仅带 WITH 的单表语句保留原有上限检查。
            if (multiTable || !batchUpdateLimitationOpened) {
                return result;
            }
        }
        PlainSelect selectBody = new PlainSelect();
        selectBody.setFromItem(table);
        selectBody.setSelectItems(Collections.singletonList(new SelectItem<>(new AllColumns())));
        selectBody.setWhere(deleteStmt.getWhere());
        if (!unsupportedAudit) {
            selectBody.setOrderByElements(deleteStmt.getOrderByElements());
            selectBody.setLimit(deleteStmt.getLimit());
        }
        // 单表 DELETE 的回查保留全部参数及其顺序，只有省略子句时才需要重建映射。
        BoundSql boundSql4Select = !unsupportedAudit && deleteStmt.getReturningClause() == null
                && deleteStmt.getOutputClause() == null
                        ? copySelectBoundSql(
                                selectBody.toString(), boundSql.getParameterMappings(), mappedStatement, boundSql)
                        : buildSelectBoundSql(selectBody, mappedStatement, boundSql);
        if (boundSql4Select == null) {
            return result;
        }
        String originalData = buildOriginalData(tableName, mappedStatement, boundSql4Select, connection);
        if (!unsupportedAudit) {
            result.setRecordStatus(originalData.startsWith("["));
            result.setChangedData(originalData);
        }
        return result;
    }

    private boolean hasUsingClause(Delete deleteStmt) {
        try {
            return CollectionUtils.isNotEmpty(deleteStmt.getUsingList());
        } catch (ClassCastException e) {
            // JSqlParser 5.4 的 getUsingList() 会把 USING 中的子查询强转为 Table。
            return true;
        }
    }

    /**
     * 设置批量更新记录条数上限
     *
     * @param limit
     * @return
     */
    public DataChangeRecorderInnerInterceptor setBatchUpdateLimit(int limit) {
        this.BATCH_UPDATE_LIMIT = limit;
        return this;
    }

    /**
     * 开启批量更新和删除的行数上限检查。关联更新、关联删除及多目标删除无法通过单表回查确定影响范围， 会跳过审计和上限检查。
     */
    public DataChangeRecorderInnerInterceptor openBatchUpdateLimitation() {
        this.batchUpdateLimitationOpened = true;
        return this;
    }

    public DataChangeRecorderInnerInterceptor configTableLimitation(String tableName, int limit) {
        this.BATCH_UPDATE_LIMIT_MAP.put(identifierKey(tableName), limit);
        return this;
    }

    /**
     * ignoredColumns = TABLE_NAME1.COLUMN1,COLUMN2; TABLE2.COLUMN1,COLUMN2; TABLE3.*; *.COLUMN1,COLUMN2 <br>
     * 多个表用分号分隔 <br>
     * TABLE_NAME1.COLUMN1,COLUMN2 : 表示忽略这个表的这2个字段 <br>
     * TABLE3.*: 表示忽略这张表的INSERT/UPDATE，delete暂时还保留 <br>
     * *.COLUMN1,COLUMN2:表示所有表的这个2个字段名都忽略
     *
     * @param properties
     */
    @Override
    public void setProperties(Properties properties) {

        String ignoredTableColumns = properties.getProperty("ignoredTableColumns");
        if (ignoredTableColumns == null || ignoredTableColumns.trim().isEmpty()) {
            return;
        }
        String[] array = ignoredTableColumns.split(";");
        for (String table : array) {
            int index = table.indexOf(".");
            if (index == -1) {
                logger.warn(
                        "invalid data={} for ignoredColumns, format should be TABLE_NAME1.COLUMN1,COLUMN2; TABLE2.COLUMN1,COLUMN2;",
                        table);
                continue;
            }
            String tableName = identifierKey(table.substring(0, index).trim());
            String[] columnArray = table.substring(index + 1).split(",");
            Set<String> columnSet = new HashSet<>(columnArray.length);
            for (String column : columnArray) {
                column = identifierKey(column.trim());
                if (column.isEmpty()) {
                    continue;
                }
                columnSet.add(column);
            }
            if ("*".equals(tableName)) {
                ignoreAllColumns.addAll(columnSet);
            } else {
                this.ignoredTableColumns.put(tableName, columnSet);
            }
        }
    }

    @Data
    public static class OperationResult {

        private String operation;
        private boolean recordStatus;
        private String tableName;
        private String changedData;
        /**
         * cost for this plugin, ms
         */
        private long cost;

        public void buildDataStr(List<DataChangedRecord> records) {
            StringBuilder sb = new StringBuilder();
            sb.append("[");
            for (DataChangedRecord r : records) {
                sb.append(r.generateUpdatedDataStr()).append(",");
            }
            if (sb.length() == 1) {
                sb.append("]");
                changedData = sb.toString();
                return;
            }
            sb.replace(sb.length() - 1, sb.length(), "]");
            changedData = sb.toString();
        }

        @Override
        public String toString() {
            return "{" + "\"tableName\":\"" + tableName + "\"," + "\"operation\":\"" + operation + "\","
                    + "\"recordStatus\":\"" + recordStatus + "\"," + "\"changedData\":" + changedData + ","
                    + "\"cost(ms)\":" + cost + "}";
        }
    }

    @Data
    public static class Columns2SelectItemsResult {

        private Column pk;
        /**
         * all column with additional columns: ID, etc.
         */
        private List<SelectItem<?>> selectItems;
        /**
         * newly added column count from meta data.
         */
        private int additionalItemCount;

        public static Columns2SelectItemsResult build(List<SelectItem<?>> selectItems, int additionalItemCount) {
            Columns2SelectItemsResult result = new Columns2SelectItemsResult();
            result.setSelectItems(selectItems);
            result.setAdditionalItemCount(additionalItemCount);
            return result;
        }
    }

    @Data
    public static class OriginalDataObj {

        private List<DataChangedRecord> originalDataObj;

        public boolean isEmpty() {
            return originalDataObj == null || originalDataObj.isEmpty();
        }

    }

    @Data
    public static class DataColumnChangeResult {

        private String columnName;
        private Object originalValue;
        private Object updateValue;

        @SuppressWarnings({"rawtypes", "unchecked"})
        public boolean isDataChanged(Object updateValue) {
            if (Objects.equals(originalValue, updateValue)) {
                return false;
            }
            if (originalValue instanceof Clob) {
                String originalStr = convertClob((Clob) originalValue);
                setOriginalValue(originalStr);
                return !originalStr.equals(updateValue);
            }
            if (originalValue instanceof Comparable) {
                Comparable original = (Comparable) originalValue;
                if (original.getClass().isInstance(updateValue)) {
                    Comparable update = (Comparable) updateValue;
                    return original.compareTo(update) != 0;
                }
            }
            return true;
        }

        public static String convertClob(Clob clobObj) {
            try {
                return clobObj.getSubString(0, (int) clobObj.length());
            } catch (Exception e) {
                try (Reader is = clobObj.getCharacterStream()) {
                    char[] chars = new char[64];
                    int readChars;
                    StringBuilder sb = new StringBuilder();
                    while ((readChars = is.read(chars)) != -1) {
                        sb.append(chars, 0, readChars);
                    }
                    return sb.toString();
                } catch (Exception e2) {
                    //ignored
                    return "unknown clobObj";
                }
            }
        }

        public static DataColumnChangeResult constrcutByUpdateVal(String columnName, Object updateValue) {
            DataColumnChangeResult res = new DataColumnChangeResult();
            res.setColumnName(columnName);
            res.setUpdateValue(updateValue);
            return res;
        }

        public static DataColumnChangeResult constrcutByOriginalVal(String columnName, Object originalValue) {
            DataColumnChangeResult res = new DataColumnChangeResult();
            res.setColumnName(columnName);
            res.setOriginalValue(originalValue);
            return res;
        }

        public String generateDataStr() {
            StringBuilder sb = new StringBuilder();
            appendJsonString(sb, columnName);
            sb.append(':');
            appendJsonString(sb, String.valueOf(originalValue) + "->" + updateValue);
            return sb.append(',').toString();
        }
    }

    @Data
    public static class DataChangedRecord {

        private String pkColumnName;
        private Object pkColumnVal;
        private List<DataColumnChangeResult> originalColumnDatas;
        private List<DataColumnChangeResult> updatedColumns;

        public boolean hasUpdate(Map<String, Object> columnNameValMap, Set<String> ignoredColumns,
                Set<String> ignoreAllColumns) {
            if (originalColumnDatas == null) {
                return true;
            }
            boolean hasUpdate = false;
            updatedColumns = new ArrayList<>(originalColumnDatas.size());
            for (DataColumnChangeResult originalColumn : originalColumnDatas) {
                final String columnName = identifierKey(originalColumn.getColumnName());
                // 取不到更新值时没有映射，显式 SET 为 null 则有映射，只有后者参与比对。
                if (!columnNameValMap.containsKey(columnName)
                        || ignoredColumns != null && ignoredColumns.contains(columnName)
                        || ignoreAllColumns.contains(columnName)) {
                    continue;
                }
                Object updatedValue = columnNameValMap.get(columnName);
                if (originalColumn.isDataChanged(updatedValue)) {
                    hasUpdate = true;
                    originalColumn.setUpdateValue(updatedValue);
                    updatedColumns.add(originalColumn);
                }
            }
            return hasUpdate;
        }

        public String generateUpdatedDataStr() {
            StringBuilder sb = new StringBuilder("{");
            if (pkColumnName != null) {
                appendJsonString(sb, pkColumnName);
                sb.append(':');
                appendJsonString(sb, String.valueOf(pkColumnVal));
                sb.append(',');
            }
            for (DataColumnChangeResult update : updatedColumns) {
                sb.append(update.generateDataStr());
            }
            if (sb.length() > 1) {
                sb.setLength(sb.length() - 1);
            }
            return sb.append('}').toString();
        }
    }

    public static class DataUpdateLimitationException extends MybatisPlusException {

        public DataUpdateLimitationException(String message) {
            super(message);
        }

        public static DataUpdateLimitationException DEFAULT = new DataUpdateLimitationException(
                "本次操作 因超过系统安全阈值 被拦截，如需继续，请联系管理员!");
    }
}

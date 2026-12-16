package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.annotation.IEnum;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.parser.JsqlParserAdapter;
import com.baomidou.mybatisplus.extension.parser.JsqlParserGlobal;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.AllColumns;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.ObjectTypeHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-06-28
 */
@Tag("unit")
class DataChangeRecorderInnerInterceptorTest {

    private final DataChangeRecorderInnerInterceptor interceptor = new DataChangeRecorderInnerInterceptor();

    @BeforeEach
    public void initProperties() {
        Properties properties = new Properties();
        properties.put("ignoredTableColumns", "`table_name1`.[column1],\"column2\"; h2user.*; *.column1,COLUMN2");
        interceptor.setProperties(properties);
    }
    @Test
    void setProperties() throws Exception {
        final Object ignoreAllColumns = getFieldValue(interceptor, "ignoreAllColumns");
        assertThat(ignoreAllColumns).isEqualTo(Set.of("COLUMN1", "COLUMN2"));
        final Object ignoredTableColumns = getFieldValue(interceptor, "ignoredTableColumns");
        assertThat(ignoredTableColumns)
                .isEqualTo(Map.of("H2USER", Set.of("*"), "TABLE_NAME1", Set.of("COLUMN1", "COLUMN2")));
    }

    private Object getFieldValue(Object obj, String fieldName) throws NoSuchFieldException, IllegalAccessException {
        final Field field = DataChangeRecorderInnerInterceptor.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(obj);
    }

    @Test
    void processInsert() {
        final Insert insert = new Insert();
        insert.setTable(new Table("H2USER"));
        final DataChangeRecorderInnerInterceptor.OperationResult operationResult = interceptor
                .processInsert(insert, null);
        assertThat("H2USER:*").isEqualTo(operationResult.getTableName());
        assertThat(operationResult.isRecordStatus()).isFalse();
        assertThat(operationResult.getChangedData()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSERT INTO audit_item (note) VALUES (#{memo})",
            "INSERT INTO audit_item SET note = #{memo}"})
    void recordsSingleColumnInsertByPosition(String sql) throws Exception {
        Configuration configuration = new Configuration();
        BoundSql boundSql = configuration.getDefaultScriptingLanguageInstance()
                .createSqlSource(configuration, sql, Map.class).getBoundSql(Map.of("memo", "first"));
        Insert statement = (Insert) JsqlParserGlobal.parse(boundSql.getSql());

        assertThat(interceptor.processInsert(statement, boundSql).getChangedData())
                .isEqualTo("[{\"NOTE\":\"null->first\"}]");
    }

    @Test
    void recordsSingleInsertParametersWithoutReadingBeanProperties() throws Exception {
        Configuration configuration = new Configuration();
        configuration.getTypeHandlerRegistry().register(StringBuilder.class, ObjectTypeHandler.class);
        var source = configuration.getDefaultScriptingLanguageInstance()
                .createSqlSource(configuration, "INSERT INTO audit_item (note) VALUES (#{note})", Object.class);
        LocalDateTime timestamp = LocalDateTime.of(2026, 1, 2, 3, 4);
        for (Object value : List.of(
                timestamp, timestamp.toLocalDate(), timestamp.toLocalTime(), Instant.EPOCH, new UUID(0, 1),
                new byte[]{1}, AuditStatus.UPDATED, new StringBuilder("custom"))) {
            BoundSql boundSql = source.getBoundSql(value);
            Insert insert = (Insert) JsqlParserGlobal.parse(boundSql.getSql());
            assertThat(interceptor.processInsert(insert, boundSql).getChangedData())
                    .isEqualTo("[{\"NOTE\":\"null->" + (value == AuditStatus.UPDATED ? 7 : value) + "\"}]");
        }
    }

    @Test
    void recordsEachSingleColumnInsertRowByPosition() throws Exception {
        Configuration configuration = new Configuration();
        String sql = "INSERT INTO audit_item (note) VALUES (#{first}), (#{second})";
        BoundSql boundSql = configuration.getDefaultScriptingLanguageInstance()
                .createSqlSource(configuration, sql, Map.class).getBoundSql(Map.of("first", "one", "second", "two"));
        Insert statement = (Insert) JsqlParserGlobal.parse(boundSql.getSql());

        assertThat(interceptor.processInsert(statement, boundSql).getChangedData())
                .isEqualTo("[{\"NOTE\":\"null->one\"},{\"NOTE\":\"null->two\"}]");
    }

    @Test
    void processUpdate() {
        final Update update = new Update();
        update.setTable(new Table("`H2USER`"));
        final DataChangeRecorderInnerInterceptor.OperationResult operationResult = interceptor
                .processUpdate(update, null, null, null);
        assertThat(operationResult.getTableName()).isEqualTo("H2USER:*");
        assertThat(operationResult.isRecordStatus()).isFalse();
        assertThat(operationResult.getChangedData()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DELETE a, b FROM audit_item a JOIN audit_ref b ON a.id = b.id",
            "DELETE a FROM audit_item a WHERE a.id = 1",
            "DELETE FROM audit_item JOIN audit_ref ON audit_item.id = audit_ref.id",
            "DELETE FROM audit_item USING audit_ref WHERE audit_item.id = audit_ref.id",
            "WITH ids AS (SELECT id FROM audit_ref) DELETE FROM audit_item WHERE id IN (SELECT id FROM ids)"})
    void skipsDeleteWhenTheTargetRowsCannotBeDetermined(String sql) throws Exception {
        Configuration configuration = new Configuration();
        var source = configuration.getDefaultScriptingLanguageInstance().createSqlSource(configuration, sql, Map.class);
        var ms = new MappedStatement.Builder(configuration, "delete", source, SqlCommandType.DELETE).build();
        var result = interceptor.processDelete((Delete) JsqlParserGlobal.parse(sql), ms, ms.getBoundSql(null), null);

        assertThat(result.isRecordStatus()).isFalse();
        assertThat(result.getChangedData()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ew", "changes"})
    void readsOnlySetBindingsWhenUpdateMixesLiteralsAndParameters(String alias) throws Exception {
        var wrapper = new UpdateWrapper<>().setParamAlias(alias).set("status", AuditStatus.UPDATED);
        String sql = "UPDATE audit_item SET deleted = 1, " + wrapper.getSqlSet()
                + ", score = #{entry.score} WHERE id = #{id} AND deleted = #{deleted}";
        Configuration configuration = new Configuration();
        BoundSql boundSql = configuration.getDefaultScriptingLanguageInstance()
                .createSqlSource(configuration, sql, Map.class)
                .getBoundSql(Map.of(alias, wrapper, "id", 42L, "deleted", 0));
        boundSql.setAdditionalParameter("entry", Map.of("score", 15));
        Statement update = JsqlParserGlobal.parse(boundSql.getSql());
        var recorder = new DataChangeRecorderInnerInterceptor() {

            @Override
            protected Map<String, Object> getUpdatedColumnDatas(String tableName, BoundSql sql, Statement statement) {
                return super.getUpdatedColumnDatas(tableName, sql, statement);
            }
        };

        assertThat(recorder.getUpdatedColumnDatas("audit_item", boundSql, update))
                .containsExactlyInAnyOrderEntriesOf(Map.of("DELETED", "1", "STATUS", "7", "SCORE", 15));
    }

    @Test
    void deparsesAuditSelectWithTheOriginalWhereOrderByAndLimitParameterPositions() throws Exception {
        Update update = (Update) JsqlParserGlobal.parse(
                "UPDATE audit_item SET note = CONCAT(?, ?) "
                        + "WHERE id IN (SELECT id FROM audit_item WHERE id = ?) AND status = ? ORDER BY id + ? LIMIT ?");
        PlainSelect select = new PlainSelect();
        select.setFromItem(update.getTable());
        select.setSelectItems(List.of(new SelectItem<>(new AllColumns())));
        select.setWhere(update.getWhere());
        select.setOrderByElements(update.getOrderByElements());
        select.setLimit(update.getLimit());
        List<Integer> positions = new ArrayList<>();

        String sql = JsqlParserAdapter.deparseSelect(select, parameter -> positions.add(parameter.getIndex()));

        assertThat(sql).isEqualTo(
                "SELECT * FROM audit_item WHERE id IN (SELECT id FROM audit_item WHERE id = ?) AND status = ? ORDER BY id + ? LIMIT ?");
        assertThat(positions).containsExactly(3, 4, 5, 6);
    }

    @Test
    void deparsesOnlyParameterNodesInAnAuditExpression() throws Exception {
        Update update = (Update) JsqlParserGlobal.parse("UPDATE audit_item SET note = CONCAT(?, '?', ?) WHERE id = ?");
        var expression = update.getUpdateSets().get(0).getValues().get(0);
        List<String> values = List.of("xx?", "oo");

        assertThat(JsqlParserAdapter.deparseExpression(expression, parameter -> values.get(parameter.getIndex() - 1)))
                .isEqualTo("CONCAT(xx?, '?', oo)");
    }

    private enum AuditStatus implements IEnum<Integer> {

        UPDATED;

        @Override
        public Integer getValue() {
            return 7;
        }
    }

    @Test
    void isDataChangedTest() {
        var columnChangeResult = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        assertThat(columnChangeResult.isDataChanged(null)).isFalse();
        assertThat(columnChangeResult.isDataChanged(BigDecimal.ZERO)).isTrue();

        columnChangeResult = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        columnChangeResult.setOriginalValue(new Object());
        assertThat(columnChangeResult.isDataChanged(null)).isTrue();
        assertThat(columnChangeResult.isDataChanged(BigDecimal.ZERO)).isTrue();

        columnChangeResult = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        columnChangeResult.setOriginalValue(new BigDecimal("0"));
        assertThat(columnChangeResult.isDataChanged(BigDecimal.ZERO)).isFalse();

        columnChangeResult = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        columnChangeResult.setOriginalValue(BigDecimal.ZERO);
        assertThat(columnChangeResult.isDataChanged(BigDecimal.ZERO)).isFalse();

        columnChangeResult = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        columnChangeResult.setOriginalValue(BigDecimal.ZERO);
        assertThat(columnChangeResult.isDataChanged("0")).isTrue();
        assertThat(columnChangeResult.isDataChanged(0)).isTrue();

        assertThat(columnChangeResult.isDataChanged(new BigDecimal("0") {
        })).isFalse();
        assertThat(columnChangeResult.isDataChanged(new BigDecimal("1") {
        })).isTrue();
    }

}

package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.baomidou.mybatisplus.annotation.IEnum;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor.DataUpdateLimitationException;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor.OperationResult;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.type.ObjectTypeHandler;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.ArgumentMatchers;
import org.mockito.stubbing.Answer;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.apache.ibatis.mapping.SqlCommandType.DELETE;
import static org.apache.ibatis.mapping.SqlCommandType.INSERT;
import static org.apache.ibatis.mapping.SqlCommandType.UPDATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * @author miemie
 * @since 2020-06-28
 */
@Tag("unit")
class DataChangeRecorderInnerInterceptorTest {

    private final Configuration configuration = new Configuration();
    private final Connection connection = mock(Connection.class);
    private final List<OperationResult> results = new ArrayList<>();
    private final List<Tuple> queries = new ArrayList<>();
    private final DataChangeRecorderInnerInterceptor interceptor = new DataChangeRecorderInnerInterceptor() {

        @Override
        protected void dealOperationResult(OperationResult result) {
            results.add(result);
        }
    };

    private void execute(SqlCommandType command, String sql, Object parameter) {
        var source = configuration.getDefaultScriptingLanguageInstance()
                .createSqlSource(configuration, sql, parameter instanceof Map ? Map.class : Object.class);
        var ms = new MappedStatement.Builder(configuration, "audit", source, command).build();
        var handler = configuration.newStatementHandler(null, ms, parameter, RowBounds.DEFAULT, null, null);
        interceptor.beforePrepare(handler, connection, null);
    }

    private void mockQuery(List<String> columns, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(prepare -> {
            String sql = prepare.getArgument(0);
            List<Object> bindings = new ArrayList<>();
            return mock(PreparedStatement.class, call -> {
                String method = call.getMethod().getName();
                if ("executeQuery".equals(method)) {
                    queries.add(tuple(sql, bindings));
                    return mockRows(columns, rows);
                }
                if (method.startsWith("set") && call.getArguments().length >= 2) {
                    assertThat(call.<Integer>getArgument(0)).isEqualTo(bindings.size() + 1);
                    bindings.add("setNull".equals(method) ? null : call.getArgument(1));
                }
                return Answers.RETURNS_DEFAULTS.answer(call);
            });
        });
    }

    private ResultSet mockRows(List<String> columns, Object[][] rows) throws SQLException {
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(metadata.getColumnCount()).thenReturn(columns.size());
        when(metadata.getColumnName(anyInt())).thenAnswer(call -> columns.get(call.<Integer>getArgument(0) - 1));
        AtomicInteger row = new AtomicInteger(-1);
        ResultSet resultSet = mock(ResultSet.class);
        Answer<Object> value = call -> rows[row.get()][call.<Integer>getArgument(0) - 1];
        when(resultSet.getObject(anyInt())).thenAnswer(value);
        when(resultSet.getObject(anyInt(), ArgumentMatchers.<Class<Object>>any())).thenAnswer(value);
        when(resultSet.getMetaData()).thenReturn(metadata);
        when(resultSet.next()).thenAnswer(call -> row.incrementAndGet() < rows.length);
        return resultSet;
    }

    @Test
    void ignoresConfiguredTablesAndColumns() {
        Properties properties = new Properties();
        properties.put("ignoredTableColumns", "`audit_item`.[secret],\"memo\"; h2user.*; *.internal");
        interceptor.setProperties(properties);

        execute(INSERT, "INSERT INTO H2USER (id) VALUES (1)", Map.of());
        execute(UPDATE, "UPDATE `H2USER` SET id = 2", Map.of());
        execute(INSERT, "INSERT INTO audit_item (secret, memo, internal, id) VALUES (1, 2, 3, 4)", Map.of());

        verifyNoInteractions(connection);
        assertThat(results)
                .extracting(
                        OperationResult::getTableName, OperationResult::isRecordStatus, OperationResult::getChangedData)
                .containsExactly(
                        tuple("H2USER:*", false, null), tuple("H2USER:*", false, null),
                        tuple("audit_item", true, "[{\"ID\":\"null->4\"}]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSERT INTO audit_item (note) VALUES (#{memo})",
            "INSERT INTO audit_item SET note = #{memo}"})
    void recordsSingleColumnInsertByPosition(String sql) {
        execute(INSERT, sql, Map.of("memo", "first"));

        verifyNoInteractions(connection);
        assertThat(results).extracting(OperationResult::getChangedData).containsExactly("[{\"NOTE\":\"null->first\"}]");
    }

    @Test
    void recordsSingleInsertParametersWithoutReadingBeanProperties() {
        configuration.getTypeHandlerRegistry().register(StringBuilder.class, ObjectTypeHandler.class);
        LocalDateTime timestamp = LocalDateTime.of(2026, 1, 2, 3, 4);
        List<String> expected = new ArrayList<>();
        for (Object value : List.of(
                timestamp, timestamp.toLocalDate(), timestamp.toLocalTime(), Instant.EPOCH, new UUID(0, 1),
                new byte[]{1}, AuditStatus.UPDATED, new StringBuilder("custom"))) {
            execute(INSERT, "INSERT INTO audit_item (note) VALUES (#{note})", value);
            expected.add("[{\"NOTE\":\"null->" + (value == AuditStatus.UPDATED ? 7 : value) + "\"}]");
        }

        verifyNoInteractions(connection);
        assertThat(results).extracting(OperationResult::getChangedData).containsExactlyElementsOf(expected);
    }

    @Test
    void recordsEachSingleColumnInsertRowByPosition() {
        execute(
                INSERT, "INSERT INTO audit_item (note) VALUES (#{first}), (#{second})",
                Map.of("first", "one", "second", "two"));

        verifyNoInteractions(connection);
        assertThat(results).extracting(OperationResult::getChangedData)
                .containsExactly("[{\"NOTE\":\"null->one\"},{\"NOTE\":\"null->two\"}]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DELETE a, b FROM audit_item a JOIN audit_ref b ON a.id = b.id",
            "DELETE a FROM audit_item a WHERE a.id = 1",
            "DELETE FROM audit_item JOIN audit_ref ON audit_item.id = audit_ref.id",
            "DELETE FROM audit_item USING audit_ref WHERE audit_item.id = audit_ref.id",
            "WITH ids AS (SELECT id FROM audit_ref) DELETE FROM audit_item WHERE id IN (SELECT id FROM ids)"})
    void skipsDeleteWhenTheTargetRowsCannotBeDetermined(String sql) {
        execute(DELETE, sql, Map.of());

        verifyNoInteractions(connection);
        assertThat(results).extracting(OperationResult::isRecordStatus, OperationResult::getChangedData)
                .containsExactly(tuple(false, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ew", "changes"})
    void readsOnlySetBindingsWhenUpdateMixesLiteralsAndParameters(String alias) throws SQLException {
        mockQuery(List.of("DELETED", "STATUS", "SCORE"), new Object[]{0, 1, 10});
        var wrapper = new UpdateWrapper<>().setParamAlias(alias).set("status", AuditStatus.UPDATED);
        String sql = "<script><bind name='entry' value='input'/>UPDATE audit_item SET deleted = 1, "
                + wrapper.getSqlSet() + ", score = #{entry.score} WHERE id = #{id} AND deleted = #{deleted}</script>";
        execute(UPDATE, sql, Map.of(alias, wrapper, "id", 42L, "deleted", 0, "input", Map.of("score", 15)));

        assertThat(queries).containsExactly(
                tuple("SELECT deleted, status, score FROM audit_item WHERE id = ? AND deleted = ?", List.of(42L, 0)));
        assertThat(results).extracting(OperationResult::getChangedData)
                .containsExactly("[{\"DELETED\":\"0->1\",\"STATUS\":\"1->7\",\"SCORE\":\"10->15\"}]");
    }

    @Test
    void skipsUnchangedWrapperEnumValues() throws SQLException {
        mockQuery(List.of("STATUS", "GRADE", "PHASE"), new Object[]{7, 3, "READY"});
        var wrapper = new UpdateWrapper<>().set("status", AuditStatus.UPDATED).set("grade", Grade.HIGH)
                .set("phase", Phase.READY);
        execute(UPDATE, "UPDATE audit_item SET " + wrapper.getSqlSet(), Map.of("ew", wrapper));

        assertThat(queries).containsExactly(tuple("SELECT status, grade, phase FROM audit_item", List.of()));
        assertThat(results).extracting(OperationResult::getChangedData).containsExactly("[]");
    }

    @Test
    void rendersEnumValuesInAssignmentExpressions() {
        execute(
                INSERT, "INSERT INTO audit_item (note) VALUES (CONCAT(#{status}, #{grade}, #{phase}))",
                Map.of("status", AuditStatus.UPDATED, "grade", Grade.HIGH, "phase", Phase.READY));

        assertThat(results).extracting(OperationResult::getChangedData)
                .containsExactly("[{\"NOTE\":\"null->CONCAT(7, 3, READY)\"}]");
    }

    @Test
    void bindsOnlyQueryParametersAndPreservesLiteralQuestionMarks() throws SQLException {
        mockQuery(List.of("NOTE"), new Object[]{"old"});
        execute(
                UPDATE,
                "UPDATE audit_item SET note = CONCAT(#{a}, '?', #{b}) "
                        + "WHERE id IN (SELECT id FROM audit_item WHERE id = #{id}) AND status = #{status} "
                        + "ORDER BY id + #{offset} LIMIT #{limit}",
                Map.of("a", "xx?", "b", "oo", "id", 42L, "status", 2, "offset", 3, "limit", 1));

        assertThat(queries).containsExactly(
                tuple(
                        "SELECT note FROM audit_item WHERE id IN "
                                + "(SELECT id FROM audit_item WHERE id = ?) AND status = ? ORDER BY id + ? LIMIT ?",
                        List.of(42L, 2, 3, 1)));
        assertThat(results).extracting(OperationResult::getChangedData)
                .containsExactly("[{\"NOTE\":\"old->CONCAT(xx?, '?', oo)\"}]");
    }

    @ParameterizedTest
    @EnumSource(value = SqlCommandType.class, names = {"UPDATE", "DELETE"})
    void preservesOrderByAndBoundLimit(SqlCommandType command) throws SQLException {
        mockQuery(List.of("NOTE"), new Object[]{"last"});
        boolean update = command == UPDATE;
        String sql = "<script><bind name='limit' value='1'/>"
                + (update ? "UPDATE audit_item SET note = #{note}" : "DELETE FROM audit_item")
                + " WHERE id >= #{id} ORDER BY id DESC LIMIT #{limit}</script>";
        execute(command, sql, Map.of("id", 42L, "note", "new"));

        assertThat(queries).containsExactly(
                tuple(
                        "SELECT " + (update ? "note" : "*") + " FROM audit_item WHERE id >= ? ORDER BY id DESC LIMIT ?",
                        List.of(42L, 1)));
        assertThat(results).extracting(OperationResult::isRecordStatus, OperationResult::getChangedData)
                .containsExactly(tuple(true, update ? "[{\"NOTE\":\"last->new\"}]" : "[{\"NOTE\":\"last\"}]"));
    }

    @Test
    void recordsEmptyLookupsInExecutionOrder() throws SQLException {
        mockQuery(List.of("NOTE"));
        execute(UPDATE, "UPDATE audit_item SET note = #{note} WHERE id = #{id}", Map.of("note", "new", "id", 42L));
        execute(DELETE, "DELETE FROM audit_item WHERE id = #{id}", Map.of("id", 43L));

        assertThat(queries).containsExactly(
                tuple("SELECT note FROM audit_item WHERE id = ?", List.of(42L)),
                tuple("SELECT * FROM audit_item WHERE id = ?", List.of(43L)));
        assertThat(results).extracting(OperationResult::getOperation, OperationResult::getChangedData)
                .containsExactly(tuple("update", "[]"), tuple("delete", "[]"));
    }

    @Test
    void checksTableLimitWithoutBindingTheSkippedDeleteCte() throws SQLException {
        mockQuery(List.of("ID"), new Object[]{42L}, new Object[]{43L});
        interceptor.configTableLimitation("[audit_item]", 1).openBatchUpdateLimitation();
        String sql = "WITH ids AS (SELECT #{other} AS id) DELETE FROM `audit_item` WHERE id >= #{id}";
        assertThatThrownBy(() -> execute(DELETE, sql, Map.of("other", 99L, "id", 42L)))
                .isInstanceOf(DataUpdateLimitationException.class);

        assertThat(queries).containsExactly(tuple("SELECT * FROM `audit_item` WHERE id >= ?", List.of(42L)));
        assertThat(results).isEmpty();
    }

    private enum Grade {

        HIGH(3);

        @EnumValue
        private final int code;

        Grade(int code) {
            this.code = code;
        }
    }

    private enum Phase {

        READY;

        @Override
        public String toString() {
            return "ready";
        }
    }

    private enum AuditStatus implements IEnum<Integer> {

        UPDATED;

        @Override
        public Integer getValue() {
            return 7;
        }
    }

    @Test
    void comparesOriginalAndUpdatedValues() {
        var column = new DataChangeRecorderInnerInterceptor.DataColumnChangeResult();
        assertThat(column.isDataChanged(null)).isFalse();
        assertThat(column.isDataChanged(BigDecimal.ZERO)).isTrue();

        column.setOriginalValue(new Object());
        assertThat(column.isDataChanged(null)).isTrue();
        assertThat(column.isDataChanged(BigDecimal.ZERO)).isTrue();

        column.setOriginalValue(new BigDecimal("0"));
        assertThat(column.isDataChanged(BigDecimal.ZERO)).isFalse();
        column.setOriginalValue(BigDecimal.ZERO);
        assertThat(column.isDataChanged(BigDecimal.ZERO)).isFalse();
        assertThat(column.isDataChanged("0")).isTrue();
        assertThat(column.isDataChanged(0)).isTrue();
        assertThat(column.isDataChanged(new BigDecimal("0") {
        })).isFalse();
        assertThat(column.isDataChanged(new BigDecimal("1") {
        })).isTrue();
    }
}

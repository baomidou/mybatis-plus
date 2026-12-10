package com.baomidou.mybatisplus.test.datapermission;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.DataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.DbTestSupport;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.schema.Column;
import org.apache.ibatis.annotations.Many;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.Connection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
@ParameterizedClass
@MethodSource("handlers")
class DataPermissionSelectTest extends DbTestSupport<DataPermissionSelectTest.DataPermissionItemMapper> {

    private int cursorCalls;
    private boolean expectPermission = true;

    DataPermissionSelectTest(DataPermissionHandler handler) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new DataPermissionInterceptor(handler));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        interceptor.addInnerInterceptor(new InnerInterceptor() {

            @Override
            public void beforeQueryCursor(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
                    BoundSql boundSql) {
                String restrictedCursor = parameter == null ? ".cursorWithoutParameters" : ".cursor";
                assertThat(ms.getId()).endsWith(expectPermission ? restrictedCursor : ".ignoredCursor");
                assertThat(rowBounds).isSameAs(RowBounds.DEFAULT);
                cursorCalls++;
            }

            @Override
            public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
                BoundSql boundSql = sh.getBoundSql();
                if (expectPermission) {
                    assertThat(boundSql.getSql()).containsOnlyOnce("dept_id = 10");
                } else {
                    assertThat(boundSql.getSql()).doesNotContain("dept_id");
                    assertThat(boundSql.getAdditionalParameter("_MP_DATA_PERMISSION_ALREADY_PARSED")).isEqualTo(false);
                }
            }
        });
        sqlSessionFactory.getConfiguration().addInterceptor(interceptor);
    }

    static List<Named<DataPermissionHandler>> handlers() {
        DataPermissionHandler legacy = (where,
                id) -> where == null ? departmentFilter() : new AndExpression(where, departmentFilter());
        MultiDataPermissionHandler multi = (table, where, id) -> departmentFilter();
        return List.of(Named.of("DataPermissionHandler", legacy), Named.of("MultiDataPermissionHandler", multi));
    }

    private static EqualsTo departmentFilter() {
        return new EqualsTo(new Column("dept_id"), new LongValue(10));
    }

    @Test
    void cursorFiltersDepartments() throws IOException {
        try (SqlSession session = sqlSession(null);
                Cursor<Integer> cursor = session.getMapper(mapper).cursor(List.of(1, 2, 3))) {
            assertThat(cursorCalls).isOne();
            assertThat(cursor).containsExactly(1, 3);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void parameterlessCursorFiltersDepartmentsOnce(ExecutorType executorType) throws IOException {
        try (SqlSession session = sqlSession(executorType);
                Cursor<Integer> cursor = session.getMapper(mapper).cursorWithoutParameters()) {
            assertThat(cursorCalls).isOne();
            assertThat(cursor).containsExactly(1, 3);
        }
    }

    @Test
    void cursorHonorsIgnore() throws IOException {
        expectPermission = false;
        try (SqlSession session = sqlSession(null);
                Cursor<Integer> cursor = session.getMapper(mapper).ignoredCursor(List.of(1, 2, 3))) {
            assertThat(cursorCalls).isOne();
            assertThat(cursor).containsExactly(1, 2, 3);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cursorReuseHonorsPermissionInEitherOrder(boolean restrictedFirst) throws IOException {
        try (SqlSession session = sqlSession(ExecutorType.REUSE)) {
            DataPermissionItemMapper itemMapper = session.getMapper(mapper);
            assertCursorPermission(itemMapper, restrictedFirst);
            assertCursorPermission(itemMapper, !restrictedFirst);
            assertThat(cursorCalls).isEqualTo(2);
        }
    }

    private void assertCursorPermission(DataPermissionItemMapper mapper, boolean restricted) throws IOException {
        expectPermission = restricted;
        List<Integer> ids = List.of(1, 2);
        try (Cursor<Integer> cursor = restricted ? mapper.cursor(ids) : mapper.ignoredCursor(ids)) {
            assertThat(cursor).containsExactlyElementsOf(restricted ? List.of(1) : ids);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "countItems")
    void pageAndCountFilterDepartmentsOnce(String countId) {
        doTest(m -> {
            Page<Integer> page = new Page<>(2, 1);
            page.setCountId(countId);
            Page<Integer> result = m.page(page);
            assertThat(cursorCalls).isZero();
            assertThat(result.getTotal()).isEqualTo(2);
            assertThat(result.getRecords()).containsExactly(3);
        });
    }

    @Test
    void autoCountHonorsPageIgnore() {
        expectPermission = false;
        doTest(m -> {
            Page<Integer> result = m.ignoredPage(new Page<>(2, 1));
            assertThat(result.getTotal()).isEqualTo(3);
            assertThat(result.getRecords()).containsExactly(2);
        });
    }

    @Test
    void nestedCollectionFiltersDepartments() {
        doTest(m -> assertThat(m.group(7).itemIds).containsExactly(1));
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_data_permission_item",
                "CREATE TABLE zz_data_permission_item (id INT PRIMARY KEY, dept_id INT, group_id INT)");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_data_permission_item VALUES (1, 10, 7), (2, 20, 7), (3, 10, 8)";
    }

    interface DataPermissionItemMapper {

        String SELECT_IDS = "SELECT id FROM zz_data_permission_item ORDER BY id";

        String SELECT_CURSOR_IDS = """
                <script>
                SELECT id FROM zz_data_permission_item WHERE id IN
                <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
                ORDER BY id
                </script>
                """;

        @Select(SELECT_CURSOR_IDS)
        Cursor<Integer> cursor(@Param("ids") List<Integer> ids);

        @Select(SELECT_IDS)
        Cursor<Integer> cursorWithoutParameters();

        @InterceptorIgnore(dataPermission = "true")
        @Select(SELECT_CURSOR_IDS)
        Cursor<Integer> ignoredCursor(@Param("ids") List<Integer> ids);

        @Select(SELECT_IDS)
        Page<Integer> page(Page<Integer> page);

        @Select("SELECT COUNT(id) FROM zz_data_permission_item")
        long countItems();

        @InterceptorIgnore(dataPermission = "true")
        @Select(SELECT_IDS)
        Page<Integer> ignoredPage(Page<Integer> page);

        @Select("SELECT DISTINCT group_id FROM zz_data_permission_item WHERE group_id = #{id}")
        @Results(@Result(column = "group_id", property = "itemIds", many = @Many(select = "itemsInGroup")))
        DataPermissionGroup group(int id);

        @Select("SELECT id FROM zz_data_permission_item WHERE group_id = #{id} ORDER BY id")
        List<Integer> itemsInGroup(int id);
    }

    static class DataPermissionGroup {

        private List<Integer> itemIds;
    }
}

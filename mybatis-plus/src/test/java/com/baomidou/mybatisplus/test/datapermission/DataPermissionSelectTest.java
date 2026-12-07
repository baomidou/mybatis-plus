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
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.ParameterizedTest;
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
            public void beforeQueryCursor(Executor executor, MappedStatement ms, Object parameter,
                    RowBounds rowBounds) {
                assertThat(ms.getId()).endsWith(expectPermission ? ".cursor" : ".ignoredCursor");
                assertThat(rowBounds).isSameAs(RowBounds.DEFAULT);
                cursorCalls++;
            }

            @Override
            public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
                String sql = sh.getBoundSql().getSql();
                if (expectPermission) {
                    assertThat(sql).containsOnlyOnce("dept_id = 10");
                } else {
                    assertThat(sql).doesNotContain("dept_id");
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
        try (SqlSession session = sqlSession(null); Cursor<Integer> cursor = session.getMapper(mapper).cursor()) {
            assertThat(cursorCalls).isOne();
            assertThat(cursor).containsExactly(1, 3);
        }
    }

    @Test
    void cursorHonorsIgnore() throws IOException {
        expectPermission = false;
        try (SqlSession session = sqlSession(null);
                Cursor<Integer> cursor = session.getMapper(mapper).ignoredCursor()) {
            assertThat(cursorCalls).isOne();
            assertThat(cursor).containsExactly(1, 2, 3);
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

        @Select(SELECT_IDS)
        Cursor<Integer> cursor();

        @InterceptorIgnore(dataPermission = "true")
        @Select(SELECT_IDS)
        Cursor<Integer> ignoredCursor();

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

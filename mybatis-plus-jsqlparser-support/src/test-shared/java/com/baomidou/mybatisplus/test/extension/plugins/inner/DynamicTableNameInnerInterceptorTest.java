package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameJsqlParserInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 动态表名内部拦截器测试
 *
 * @author miemie, hcl
 * @since 2020-07-16
 */
class DynamicTableNameInnerInterceptorTest {

    private static DynamicTableNameInnerInterceptor dynamicTableInterceptor(boolean useJsqlParser) {
        return useJsqlParser
                ? new DynamicTableNameJsqlParserInnerInterceptor((sql, table) -> table + "_r")
                : new DynamicTableNameInnerInterceptor((sql, table) -> table + "_r");
    }

    @Tag("unit")
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rewritesCursorSqlBeforeStatementPreparation(boolean useJsqlParser) {
        DynamicTableNameInnerInterceptor interceptor = dynamicTableInterceptor(useJsqlParser);
        Configuration configuration = new Configuration();
        ParameterMapping mapping = new ParameterMapping.Builder(configuration, "id", Integer.class).build();
        StaticSqlSource sqlSource = new StaticSqlSource(configuration, "SELECT id FROM t_user WHERE id = ?",
                Collections.singletonList(mapping));
        MappedStatement statement = new MappedStatement.Builder(configuration, "test.cursor", sqlSource,
                SqlCommandType.SELECT).build();
        BoundSql sql = statement.getBoundSql(1);

        interceptor.beforeQueryCursor(null, statement, 1, RowBounds.DEFAULT, sql);

        assertThat(sql.getSql()).isEqualTo("SELECT id FROM t_user_r WHERE id = ?");
        assertThat(sql.getParameterMappings()).containsExactly(mapping);
    }

    @Tag("integration")
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void autoCountHonorsDynamicTableNameIgnore(boolean useJsqlParser) throws SQLException {
        DynamicTableNameInnerInterceptor dynamic = dynamicTableInterceptor(useJsqlParser);
        AtomicInteger hookCalls = new AtomicInteger();
        dynamic.setHook(hookCalls::incrementAndGet);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(dynamic);
        plugins.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));

        UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:", "sa", "");
        MybatisConfiguration configuration = new MybatisConfiguration(
                new Environment("pagination", new JdbcTransactionFactory(), dataSource));
        configuration.addInterceptor(plugins);
        configuration.addMapper(DynamicTablePageMapper.class);
        try (SqlSession session = new MybatisSqlSessionFactoryBuilder().build(configuration).openSession();
                Statement statement = session.getConnection().createStatement()) {
            statement.execute("CREATE TABLE zz_dynamic_page (id INT PRIMARY KEY)");
            statement.execute("INSERT INTO zz_dynamic_page VALUES (1), (2)");
            statement.execute("CREATE TABLE zz_dynamic_page_r (id INT PRIMARY KEY)");
            statement.execute("INSERT INTO zz_dynamic_page_r VALUES (10), (20), (30)");

            DynamicTablePageMapper mapper = session.getMapper(DynamicTablePageMapper.class);
            Page<Integer> ignored = mapper.ignoredPage(new Page<>(2, 1));
            assertThat(ignored.getTotal()).isEqualTo(2);
            assertThat(ignored.getRecords()).containsExactly(2);
            assertThat(hookCalls.get()).isZero();

            Page<Integer> rewritten = mapper.page(new Page<>(2, 1));
            assertThat(rewritten.getTotal()).isEqualTo(3);
            assertThat(rewritten.getRecords()).containsExactly(20);
            assertThat(hookCalls.get()).isOne();
        }
    }

    interface DynamicTablePageMapper {

        String SELECT_IDS = "SELECT id FROM zz_dynamic_page ORDER BY id";

        @InterceptorIgnore(dynamicTableName = "true")
        @Select(SELECT_IDS)
        Page<Integer> ignoredPage(Page<Integer> page);

        @Select(SELECT_IDS)
        Page<Integer> page(Page<Integer> page);
    }

    /**
     * 测试 SQL 中的动态表名替换
     */
    @Tag("unit")
    @Test
    @SuppressWarnings({"SqlDialectInspection", "SqlNoDataSourceInspection"})
    void doIt() {
        DynamicTableNameInnerInterceptor interceptor = new DynamicTableNameInnerInterceptor();
        interceptor.setTableNameHandler((sql, tableName) -> tableName + "_r");

        // 表名相互包含
        String origin = "SELECT * FROM t_user, t_user_role";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM t_user_r, t_user_role_r");

        // 表名在末尾
        origin = "SELECT * FROM t_user";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM t_user_r");

        // 表名前后有注释
        origin = "SELECT * FROM /**/t_user/* t_user */";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM /**/t_user_r/* t_user */");

        // 值中带有表名
        origin = "SELECT * FROM t_user WHERE name = 't_user'";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM t_user_r WHERE name = 't_user'");

        // 别名被声明要替换
        origin = "SELECT t_user.* FROM t_user_real t_user";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT t_user.* FROM t_user_real_r t_user");

        // 别名被声明要替换
        origin = "SELECT t.* FROM t_user_real t left join entity e on e.id = t.id";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("SELECT t.* FROM t_user_real_r t left join entity_r e on e.id = t.id");
    }

    /**
     * Codex review on PR #7353 (2026-12-02): a '(' inside a string literal inside a derived table must not swallow the
     * outer table, and a comma inside a quoted alias must not split the alias — the rewritten SQL must keep both tables
     * and leave the alias intact.
     */
    @Tag("unit")
    @Test
    void shouldRewriteTablesWithStringLiteralParenAndQuotedAlias() {
        DynamicTableNameInnerInterceptor interceptor = new DynamicTableNameInnerInterceptor();
        interceptor.setTableNameHandler((sql, tableName) -> tableName + "_r");

        String origin = "SELECT * FROM (SELECT '(' AS label FROM table1), table2";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("SELECT * FROM (SELECT '(' AS label FROM table1_r), table2_r");

        origin = "SELECT * FROM table1 AS \"a,b\", table2";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM table1_r AS \"a,b\", table2_r");

        origin = "SELECT * FROM t_user (NOLOCK)";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM t_user_r (NOLOCK)");
    }

    @Tag("unit")
    @Test
    @SuppressWarnings({"SqlDialectInspection", "SqlNoDataSourceInspection"})
    void shouldRewriteTablesWithoutRewritingHintsOrTableValuedFunctions() {
        DynamicTableNameInnerInterceptor interceptor = new DynamicTableNameInnerInterceptor();
        interceptor.setTableNameHandler((sql, tableName) -> tableName + "_r");

        String origin = "SELECT * FROM table1 AS t WITH (NOLOCK), table2";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM table1_r AS t WITH (NOLOCK), table2_r");

        origin = "SELECT * FROM table1 t (NOLOCK), table2";
        assertThat(interceptor.changeTable(origin)).isEqualTo("SELECT * FROM table1_r t (NOLOCK), table2_r");

        origin = "SELECT * FROM table1, json_each(table1.tags) AS j, table2";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("SELECT * FROM table1_r, json_each(table1.tags) AS j, table2_r");
    }
}

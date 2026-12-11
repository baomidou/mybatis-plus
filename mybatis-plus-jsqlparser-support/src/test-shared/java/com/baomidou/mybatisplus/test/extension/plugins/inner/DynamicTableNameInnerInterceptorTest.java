package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameJsqlParserInnerInterceptor;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 动态表名内部拦截器测试
 *
 * @author miemie, hcl
 * @since 2020-07-16
 */
@Tag("unit")
class DynamicTableNameInnerInterceptorTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rewritesCursorSqlBeforeStatementPreparation(boolean useJsqlParser) {
        DynamicTableNameInnerInterceptor interceptor = useJsqlParser
                ? new DynamicTableNameJsqlParserInnerInterceptor((sql, table) -> table + "_r")
                : new DynamicTableNameInnerInterceptor((sql, table) -> table + "_r");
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

    /**
     * 测试 SQL 中的动态表名替换
     */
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

    /**
     * Copilot review on PR #7370 (2026-12-05): 多表 DELETE 的删除目标要和 FROM 一侧一起改写， UPDATE 的逗号表列表也不能挡住后面的 JOIN
     * 与子查询，派生表别名不能被当成表名。
     */
    @Test
    @SuppressWarnings({"SqlDialectInspection", "SqlNoDataSourceInspection"})
    void shouldRewriteMultiTableDeleteTargetsAndUpdateTableLists() {
        DynamicTableNameInnerInterceptor interceptor = new DynamicTableNameInnerInterceptor();
        interceptor.setTableNameHandler((sql, tableName) -> tableName + "_r");

        // 删除目标是真实表名时要同步改写，否则 MySQL 找不到与 FROM 匹配的删除目标
        String origin = "DELETE t_order FROM t_order";
        assertThat(interceptor.changeTable(origin)).isEqualTo("DELETE t_order_r FROM t_order_r");

        // 删除目标是别名时不改写，别名声明保持不变
        origin = "DELETE o, i FROM t_order o JOIN t_order_item i ON o.id = i.order_id";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("DELETE o, i FROM t_order_r o JOIN t_order_item_r i ON o.id = i.order_id");

        // 逗号表列表之后的 JOIN 仍要解析
        origin = "UPDATE t_order o JOIN t_order_item i ON o.id = i.order_id SET o.status = 1";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("UPDATE t_order_r o JOIN t_order_item_r i ON o.id = i.order_id SET o.status = 1");

        origin = "UPDATE t_order o, t_order_item i SET o.status = 1";
        assertThat(interceptor.changeTable(origin)).isEqualTo("UPDATE t_order_r o, t_order_item_r i SET o.status = 1");

        // 逗号表列表里的派生表：括号内的表要改写，隐式别名 i 不能被当成表名
        origin = "UPDATE t_order o, (SELECT order_id FROM t_order_item) i SET o.status = i.order_id";
        assertThat(interceptor.changeTable(origin))
                .isEqualTo("UPDATE t_order_r o, (SELECT order_id FROM t_order_item_r) i SET o.status = i.order_id");
    }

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

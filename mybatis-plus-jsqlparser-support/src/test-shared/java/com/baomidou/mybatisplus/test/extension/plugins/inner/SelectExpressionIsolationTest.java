package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.BaseMultiTableInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.test.extension.parser.JSqlParserRenderings;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.schema.Column;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
class SelectExpressionIsolationTest {

    private UnpooledDataSource datasource;
    private Connection connection;

    @BeforeEach
    void setup() throws Exception {
        datasource = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:" + UUID.randomUUID(), "sa", "");
        connection = datasource.getConnection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE zz_expression_anchor(id INT,tenant_id INT)");
            statement.execute("INSERT INTO zz_expression_anchor VALUES(1,1),(2,2)");
            statement.execute("CREATE TABLE zz_expression_secret(secret INT,tenant_id INT)");
            statement.execute("INSERT INTO zz_expression_secret VALUES(10,1),(900,2)");
        }
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    static Stream<Arguments> projections() {
        String subquery = "(SELECT MAX(secret) FROM zz_expression_secret)";
        return Stream
                .of(
                        subquery, subquery + " + 0", "CASE WHEN id=1 THEN " + subquery + " ELSE 0 END",
                        "CASE WHEN " + subquery + " > 50 THEN 900 ELSE 10 END", "CAST(" + subquery + " AS INTEGER)",
                        "COALESCE(" + subquery + " + 0,0)", "ABS(CASE WHEN id=1 THEN " + subquery + " ELSE 0 END)",
                        "-(-" + subquery + ")",
                        "CASE WHEN EXISTS(SELECT 1 FROM zz_expression_secret WHERE secret>50) THEN 900 ELSE 10 END")
                .flatMap(expression -> Stream.of(Arguments.of(expression, false), Arguments.of(expression, true)));
    }

    @ParameterizedTest
    @MethodSource("projections")
    void nestedProjectionOnlyReadsAllowedRows(String projection, boolean permission) throws Exception {
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String rewritten = interceptor
                .parserSingle("SELECT " + projection + " FROM zz_expression_anchor WHERE id=1", "projectionMapper");
        assertThat(rows(rewritten)).containsExactly(10);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void hiddenRowsCannotChangeJoinMatchesOrGroupEligibility(boolean permission) throws Exception {
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String join = "SELECT a.id FROM zz_expression_anchor a LEFT JOIN zz_expression_secret s "
                + "ON s.secret = (SELECT MAX(secret) FROM zz_expression_secret) WHERE s.secret IS NOT NULL";
        String having = "SELECT id FROM zz_expression_anchor GROUP BY id "
                + "HAVING EXISTS (SELECT 1 FROM zz_expression_secret WHERE secret > 50)";
        assertThat(rows(interceptor.parserSingle(join, "projectionMapper"))).containsExactly(1);
        assertThat(rows(interceptor.parserSingle(having, "projectionMapper"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void hiddenRowsCannotChangeTheFirstResult(boolean permission) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO zz_expression_anchor VALUES(900,1)");
        }
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String sql = "SELECT id FROM zz_expression_anchor "
                + "ORDER BY ABS(id - (SELECT MAX(secret) FROM zz_expression_secret)) LIMIT 1";
        assertThat(rows(interceptor.parserSingle(sql, "projectionMapper"))).containsExactly(1);
    }

    static Stream<Arguments> predicates() {
        String maximum = "(SELECT MAX(secret) FROM zz_expression_secret)";
        String restricted = "(SELECT secret FROM zz_expression_secret WHERE secret > 50)";
        return Stream
                .of(
                        "COALESCE(" + maximum + ", 0) > 50", "CAST(" + maximum + " AS INTEGER) > 50",
                        "CASE WHEN " + maximum + " > 50 THEN 1 ELSE 0 END = 1", restricted + " IS NOT NULL",
                        maximum + " BETWEEN 50 AND 1000", "50 BETWEEN 0 AND " + maximum, maximum + " IN (900, 901)",
                        "900 IN (" + maximum + ", 901)",
                        "CASE WHEN EXISTS(SELECT 1 FROM zz_expression_secret WHERE secret > 50) THEN 1 ELSE 0 END = 1",
                        "EXISTS(SELECT 1 FROM zz_expression_secret WHERE secret > 50)",
                        "id IN (SELECT tenant_id FROM zz_expression_secret WHERE secret > 50)", maximum + " > 50")
                .flatMap(predicate -> Stream.of(Arguments.of(predicate, false), Arguments.of(predicate, true)));
    }

    @ParameterizedTest
    @MethodSource("predicates")
    void nestedPredicatesOnlyReadAllowedRows(String predicate, boolean permission) throws Exception {
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String rewritten = interceptor
                .parserSingle("SELECT id FROM zz_expression_anchor WHERE " + predicate, "projectionMapper");
        assertThat(rows(rewritten)).as(rewritten).isEmpty();
    }

    static Stream<Arguments> nestedWithQueries() {
        String with = "WITH counted AS (SELECT COUNT(*) AS total, MIN(src.tenant_id) AS tenant_id "
                + "FROM zz_expression_anchor src) ";
        String count = with + "SELECT total FROM counted";
        return Stream
                .of(
                        "SELECT total FROM (" + count + ") t",
                        "SELECT id FROM zz_expression_anchor WHERE id IN (" + count + ")", "(" + count + ")",
                        "WITH nested_count AS (" + with + "SELECT * FROM counted) SELECT total FROM nested_count",
                        "(" + count + " UNION SELECT 1)")
                .flatMap(sql -> Stream.of(Arguments.of(sql, false), Arguments.of(sql, true)));
    }

    @ParameterizedTest
    @MethodSource("nestedWithQueries")
    void nestedWithCountsOnlyAllowedRows(String sql, boolean permission) throws Exception {
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String rewritten = interceptor.parserSingle(sql, "projectionMapper");
        assertThat(rewritten).containsOnlyOnce("src.tenant_id = 1");
        // H2 2.4.240 只在子查询位置接受以 (WITH 开头的查询。
        String executable = sql.startsWith("(") ? "SELECT * FROM " + rewritten + " t" : rewritten;
        assertThat(rows(executable)).containsExactly(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void selectWithDataModifyingCteFiltersTheOuterQuery(boolean permission) {
        BaseMultiTableInnerInterceptor interceptor = permission ? permission() : tenant();
        String sql = "WITH changed AS (DELETE FROM accounts WHERE id = ? RETURNING id, tenant_id) "
                + "SELECT c.id FROM changed c WHERE c.id > ?";
        if (JSqlParserRenderings.SUPPORTS_DATA_MODIFYING_CTE) {
            assertThat(interceptor.parserSingle(sql, "projectionMapper")).isEqualTo(sql + " AND c.tenant_id = 1");
        } else {
            assertThatThrownBy(() -> interceptor.parserSingle(sql, "projectionMapper"))
                    .isInstanceOf(MybatisPlusException.class).hasMessageContaining("Failed to process");
        }
    }

    @Test
    void predicateSubqueriesAreVisitedOnceAndIgnoredTablesStayIgnored() {
        List<String> visited = new ArrayList<>();
        DataPermissionInterceptor interceptor = new DataPermissionInterceptor(
                (MultiDataPermissionHandler) (table, where, id) -> {
                    assertThat(id).isEqualTo("predicateMapper");
                    visited.add(table.getName());
                    return "public_limits".equals(table.getName())
                            ? null
                            : new EqualsTo(new Column(table.getAlias().getName() + ".allowed"), new LongValue(1));
                });
        String sql = "SELECT a.id FROM accounts a WHERE COALESCE((SELECT MAX(s.amount) FROM secrets s "
                + "WHERE s.id = :first), 0) > :second AND EXISTS (SELECT 1 FROM public_limits p WHERE p.id = a.id)";
        assertThat(interceptor.parserSingle(sql, "predicateMapper")).isEqualTo(
                "SELECT a.id FROM accounts a WHERE COALESCE((SELECT MAX(s.amount) FROM secrets s "
                        + "WHERE s.id = :first AND s.allowed = 1), 0) > :second "
                        + "AND EXISTS (SELECT 1 FROM public_limits p WHERE p.id = a.id) AND a.allowed = 1");
        assertThat(visited).containsExactly("secrets", "public_limits", "accounts");
    }

    @Test
    void mapperExecutionFiltersWrappedSubquery() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("projection", new JdbcTransactionFactory(), datasource));
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(tenant());
        configuration.addInterceptor(plugins);
        configuration.addMapper(ProjectionMapper.class);
        try (SqlSession session = new MybatisSqlSessionFactoryBuilder().build(configuration).openSession()) {
            assertThat(session.getMapper(ProjectionMapper.class).value()).isEqualTo(10);
        }
    }

    @Test
    void visitsEachSelectOnceAndPreservesIgnoredTables() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        TenantLineInnerInterceptor interceptor = new TenantLineInnerInterceptor(new TenantLineHandler() {

            @Override
            public Expression getTenantId() {
                calls.incrementAndGet();
                return new LongValue(1);
            }
        });
        String sql = "SELECT ABS((SELECT MAX(secret) FROM zz_expression_secret) + 0) FROM zz_expression_anchor WHERE id=1";
        assertThat(rows(interceptor.parserSingle(sql, null))).containsExactly(10);
        assertThat(calls).hasValue(2);
        interceptor.setTenantLineHandler(new TenantLineHandler() {

            @Override
            public Expression getTenantId() {
                return new LongValue(1);
            }

            @Override
            public boolean ignoreTable(String tableName) {
                return "zz_expression_secret".equals(tableName);
            }
        });
        assertThat(rows(interceptor.parserSingle(sql, null))).containsExactly(900);
    }

    @Test
    void insertSelectUsesTheTargetTenantWhenBothSourcesHaveTenantColumns() throws Exception {
        String sql = "INSERT INTO zz_expression_anchor (id) "
                + "SELECT s.secret FROM zz_expression_anchor a JOIN zz_expression_secret s ON a.tenant_id = s.tenant_id";
        try (Statement statement = connection.createStatement()) {
            assertThat(statement.executeUpdate(tenant().parserMulti(sql, "projectionMapper"))).isOne();
        }
        assertThat(rows("SELECT tenant_id FROM zz_expression_anchor WHERE id = 10")).containsExactly(1);
        assertThat(rows("SELECT id FROM zz_expression_anchor WHERE id = 900")).isEmpty();
    }

    @Test
    void permissionUpdateCannotCopyHiddenValuesIntoAnAllowedRow() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE zz_expression_anchor ADD balance INT");
            String sql = permission().parserMulti(
                    "UPDATE zz_expression_anchor SET balance = COALESCE((SELECT MAX(secret) FROM zz_expression_secret), 0) WHERE id = 1",
                    "projectionMapper");
            assertThat(statement.executeUpdate(sql)).isEqualTo(1);
        }
        assertThat(rows("SELECT balance FROM zz_expression_anchor WHERE id = 1")).containsExactly(10);
    }

    @Test
    void permissionDeleteCannotUseHiddenRowsToMatchAllowedRecords() throws Exception {
        String sql = permission().parserMulti(
                "DELETE FROM zz_expression_anchor WHERE EXISTS (SELECT 1 FROM zz_expression_secret WHERE secret > 50)",
                "projectionMapper");
        try (Statement statement = connection.createStatement()) {
            assertThat(statement.executeUpdate(sql)).isZero();
        }
        assertThat(rows("SELECT id FROM zz_expression_anchor ORDER BY id")).containsExactly(1, 2);
    }

    private static TenantLineInnerInterceptor tenant() {
        return new TenantLineInnerInterceptor(new TenantLineHandler() {

            @Override
            public Expression getTenantId() {
                return new LongValue(1);
            }
        });
    }

    private static DataPermissionInterceptor permission() {
        return new DataPermissionInterceptor((MultiDataPermissionHandler) (table, where, id) -> {
            assertThat(id).isEqualTo("projectionMapper");
            return new EqualsTo(new Column(table, "tenant_id"), new LongValue(1));
        });
    }

    private List<Integer> rows(String sql) throws Exception {
        List<Integer> result = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                result.add(rs.getInt(1));
            }
        }
        return result;
    }

    interface ProjectionMapper {

        @Select("SELECT CASE WHEN id=1 THEN (SELECT MAX(secret) FROM zz_expression_secret) ELSE 0 END FROM zz_expression_anchor WHERE id=1")
        int value();
    }
}

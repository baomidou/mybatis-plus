package com.baomidou.mybatisplus.test.dynamictablename;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TableNameHandler;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameJsqlParserInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.test.DbTestSupport;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.executor.BatchResult;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.RoutingStatementHandler;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.TransactionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
class DynamicTableNameExecutorTest extends DbTestSupport<DynamicTableNameExecutorTest.CacheMapper> {

    private String month;
    private int hooks;

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void routesEachWriteBeforeStatementReuse(ExecutorType executorType) throws SQLException {
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        DynamicTableNameInnerInterceptor routing = new DynamicTableNameInnerInterceptor((sql, table) -> table + month);
        routing.setHook(() -> hooks++);
        plugins.addInnerInterceptor(routing);
        sqlSessionFactory.getConfiguration().addInterceptor(plugins);

        List<BatchResult> batches;
        List<String> prepared = new ArrayList<>();
        try (Connection connection = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource()
                .getConnection()) {
            connection.setAutoCommit(false);
            Connection observed = interceptPrepareStatement(connection, sql -> {
                prepared.add(sql);
                return sql;
            });
            try (SqlSession session = sqlSessionFactory.openSession(executorType, observed)) {
                CacheMapper mapper = session.getMapper(CacheMapper.class);
                month = "_01";
                mapper.insert(1);
                mapper.insert(2);
                month = "_02";
                mapper.insert(3);
                month = "_01";
                mapper.insert(4);
                batches = session.flushStatements();
                String january = "insert into t_executor_shard_01 values (?)";
                String february = "insert into t_executor_shard_02 values (?)";
                switch (executorType) {
                    case SIMPLE -> assertThat(prepared).containsExactly(january, january, february, january);
                    case REUSE -> assertThat(prepared).containsExactly(january, february);
                    case BATCH -> assertThat(prepared).containsExactly(january, february, january);
                }
                mapper.insertIgnored(5);
                session.commit();
            }
        }

        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01 order by id", Integer.class))
                .containsExactly(1, 2, 4);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_02", Integer.class)).containsExactly(3);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard", Integer.class)).containsExactly(5);
        assertThat(hooks).isEqualTo(4);
        if (executorType == ExecutorType.BATCH) {
            assertThat(batches).extracting(BatchResult::getSql).containsExactly(
                    "insert into t_executor_shard_01 values (?)", "insert into t_executor_shard_02 values (?)",
                    "insert into t_executor_shard_01 values (?)");
            assertThat(batches).extracting(batch -> batch.getParameterObjects().size()).containsExactly(2, 1, 1);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void appliesEachRegisteredTableHandlerOnce(ExecutorType executorType) {
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new DynamicTableNameInnerInterceptor((sql, table) -> table + "_"));
        plugins.addInnerInterceptor(new DynamicTableNameJsqlParserInnerInterceptor((sql, table) -> table + month));
        sqlSessionFactory.getConfiguration().addInterceptor(plugins);
        doTestAutoCommitWithExecutor(executorType, mapper -> {
            month = "01";
            mapper.insert(1);
            month = "02";
            mapper.insert(2);
        });
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(1);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_02", Integer.class)).containsExactly(2);
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void tenantRuleSeesLogicalTableWhenRegisteredBeforeRouting(ExecutorType executorType) {
        resetTenantTable();
        List<String> seen = new ArrayList<>();
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {

            @Override
            public Expression getTenantId() {
                return new LongValue(17);
            }

            @Override
            public boolean ignoreTable(String table) {
                seen.add(table);
                return "t_executor_tenant".equalsIgnoreCase(table);
            }
        }));
        plugins.addInnerInterceptor(new DynamicTableNameInnerInterceptor((sql, table) -> table + "_01"));
        sqlSessionFactory.getConfiguration().addInterceptor(plugins);
        doTestAutoCommitWithExecutor(executorType, mapper -> mapper.insertTenant(1));
        assertThat(seen).containsExactly("t_executor_tenant");
        assertThat(jdbcTemplate.queryForList("select tenant_id from t_executor_tenant_01", Integer.class))
                .containsExactly((Integer) null);
    }

    @Test
    void batchPreparesEachWriteWhenTenantAndRoutingPluginsAreCombined() throws SQLException {
        resetTenantTable();
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(() -> new LongValue(17)));
        plugins.addInnerInterceptor(new DynamicTableNameInnerInterceptor((sql, table) -> table + "_01"));
        sqlSessionFactory.getConfiguration().addInterceptor(plugins);

        List<String> prepared = new ArrayList<>();
        try (Connection connection = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource()
                .getConnection()) {
            connection.setAutoCommit(false);
            Connection observed = interceptPrepareStatement(connection, sql -> {
                prepared.add(sql);
                return sql;
            });
            try (SqlSession session = sqlSessionFactory.openSession(ExecutorType.BATCH, observed)) {
                CacheMapper mapper = session.getMapper(CacheMapper.class);
                mapper.insertTenant(1);
                mapper.insertTenant(2);
                assertThat(prepared).hasSize(2).containsOnly(prepared.get(0));
                assertThat(session.flushStatements()).extracting(batch -> batch.getParameterObjects().size())
                        .containsExactly(1, 1);
                session.commit();
            }
        }
        assertThat(
                jdbcTemplate.queryForList(
                        "select id from t_executor_tenant_01 where tenant_id = 17 order by id", Integer.class))
                .containsExactly(1, 2);
    }

    private void resetTenantTable() {
        jdbcTemplate.execute("drop table if exists t_executor_tenant_01");
        jdbcTemplate.execute("create table t_executor_tenant_01 (id int primary key, tenant_id int)");
    }

    @ParameterizedTest
    @CsvSource({"BATCH, WRAP_CONNECTION", "REUSE, WRAP_CONNECTION", "BATCH, RETURN_STATEMENT",
            "REUSE, RETURN_STATEMENT"})
    void routesUsingTheStatementProvidedByTheNativePlugin(ExecutorType executorType, PrepareMode mode) {
        registerRouting((sql, table) -> table);
        NativePrepareRouter nativeRouter = new NativePrepareRouter(mode);
        sqlSessionFactory.getConfiguration().addInterceptor(nativeRouter);

        doTestAutoCommitWithExecutor(executorType, mapper -> {
            nativeRouter.table = "t_executor_shard_01";
            mapper.insert(1);
            nativeRouter.table = "t_executor_shard_02";
            mapper.insert(2);
        });
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(1);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_02", Integer.class)).containsExactly(2);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard", Integer.class)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = ExecutorType.class, names = {"BATCH", "REUSE"})
    void honorsPreparePluginInstalledByStatementHandlerFactory(ExecutorType executorType) {
        NativePrepareRouter factoryRouter = new NativePrepareRouter(PrepareMode.RETURN_STATEMENT);
        MybatisConfiguration configuration = new MybatisConfiguration(
                sqlSessionFactory.getConfiguration().getEnvironment()) {

            @Override
            public StatementHandler newStatementHandler(Executor executor, MappedStatement ms, Object parameter,
                    RowBounds rowBounds, ResultHandler resultHandler, BoundSql boundSql) {
                StatementHandler raw = new RoutingStatementHandler(executor, ms, parameter, rowBounds, resultHandler,
                        boundSql);
                return (StatementHandler) interceptorChain.pluginAll(factoryRouter.plugin(raw));
            }
        };
        configuration.addMapper(CacheMapper.class);
        sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(configuration);
        registerRouting((sql, table) -> table);
        doTestAutoCommitWithExecutor(executorType, mapper -> {
            factoryRouter.table = "t_executor_shard_01";
            mapper.insert(1);
            factoryRouter.table = "t_executor_shard_02";
            mapper.insert(2);
        });
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(1);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_02", Integer.class)).containsExactly(2);
    }

    @Test
    void keepsBatchTogetherAfterInnerGetBoundSqlPluginReturns() {
        ObserveBoundSql observer = new ObserveBoundSql();
        sqlSessionFactory.getConfiguration().addInterceptor(observer);
        registerRouting((sql, table) -> table + "_01");
        try (SqlSession session = sqlSession(ExecutorType.BATCH)) {
            CacheMapper mapper = session.getMapper(CacheMapper.class);
            mapper.insert(1);
            mapper.insert(2);
            assertThat(session.flushStatements()).singleElement()
                    .satisfies(batch -> assertThat(batch.getParameterObjects()).hasSize(2));
            session.commit();
        }
        assertThat(observer.calls).isEqualTo(2);
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01 order by id", Integer.class))
                .containsExactly(1, 2);
    }

    @Test
    void reuseHonorsGeneratedKeyOptionsWhenTwoMappersRouteToTheSameSql() {
        jdbcTemplate.execute("drop table if exists t_executor_shard_keys");
        jdbcTemplate.execute(
                "create table t_executor_shard_keys (id int generated always as identity primary key, label varchar(20))");
        registerRouting((sql, table) -> "t_executor_shard_keys");
        sqlSessionFactory.getConfiguration().addMapper(GeneratedKeyMapper.class);
        Map<String, Object> second = new HashMap<>();
        second.put("label", "second");
        try (SqlSession session = sqlSession(ExecutorType.REUSE)) {
            session.getMapper(CacheMapper.class).insertLabel("first");
            session.getMapper(GeneratedKeyMapper.class).insertLabel(second);
            session.commit();
        }
        assertThat(jdbcTemplate.queryForList("select label from t_executor_shard_keys order by id", String.class))
                .containsExactly("first", "second");
        assertThat(second.get("id")).isEqualTo(
                jdbcTemplate
                        .queryForObject("select id from t_executor_shard_keys where label = 'second'", Integer.class));
    }

    @ParameterizedTest
    @EnumSource(value = ExecutorType.class, names = {"BATCH", "REUSE"})
    void routesAfterTheOuterGetBoundSqlPluginReturns(ExecutorType executorType) {
        registerRouting((sql, table) -> table + "_01");
        sqlSessionFactory.getConfiguration().addInterceptor(new RenameLogicalTable());
        doTestAutoCommitWithExecutor(executorType, mapper -> mapper.insertAlias(7));
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(7);
    }

    @ParameterizedTest
    @EnumSource(value = ExecutorType.class, names = {"BATCH", "REUSE"})
    void preparesAndBindsWithTheSameNativePluginInstance(ExecutorType executorType) {
        registerRouting((sql, table) -> table + "_01");
        StatefulPreparation plugin = new StatefulPreparation();
        sqlSessionFactory.getConfiguration().addInterceptor(plugin);
        doTestAutoCommitWithExecutor(executorType, mapper -> mapper.insert(8));
        assertThat(plugin.wrapperCount).isOne();
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(8);
    }

    @Test
    void batchBindingFailureLeavesNoBatchToFlush() {
        registerRouting((sql, table) -> table + "_01");
        sqlSessionFactory.getConfiguration().addInterceptor(new RejectFirstBinding());
        try (SqlSession session = sqlSession(ExecutorType.BATCH)) {
            CacheMapper mapper = session.getMapper(CacheMapper.class);
            assertThatThrownBy(() -> mapper.insert(9)).hasRootCauseInstanceOf(SQLException.class)
                    .hasRootCauseMessage("binding rejected");
            assertThat(session.flushStatements()).isEmpty();
            session.commit();
        }
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).isEmpty();
    }

    @Test
    void reuseClosesFailedIndependentStatementBeforeTheNextWrite() throws SQLException {
        registerRouting((sql, table) -> table);
        NativePrepareRouter router = new NativePrepareRouter(PrepareMode.RETURN_STATEMENT);
        router.table = "t_executor_shard_01";
        sqlSessionFactory.getConfiguration().addInterceptor(router);
        RejectFirstBinding binding = new RejectFirstBinding();
        sqlSessionFactory.getConfiguration().addInterceptor(binding);

        try (SqlSession session = sqlSession(ExecutorType.REUSE)) {
            CacheMapper mapper = session.getMapper(CacheMapper.class);
            assertThatThrownBy(() -> mapper.insert(1)).hasRootCauseInstanceOf(SQLException.class)
                    .hasRootCauseMessage("binding rejected");
            assertThat(binding.statements).hasSize(1);
            Statement failed = binding.statements.get(0);
            assertThat(failed.isClosed()).isTrue();

            mapper.insert(2);
            assertThat(binding.statements).hasSize(2);
            assertThat(binding.statements.get(1)).isNotSameAs(failed);
            session.commit();
        }
        assertThat(jdbcTemplate.queryForList("select id from t_executor_shard_01", Integer.class)).containsExactly(2);
    }

    private void registerRouting(TableNameHandler handler) {
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new DynamicTableNameInnerInterceptor(handler));
        sqlSessionFactory.getConfiguration().addInterceptor(plugins);
    }

    private static Connection interceptPrepareStatement(Connection target, UnaryOperator<String> interceptSql) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    if ("prepareStatement".equals(method.getName())) {
                        args[0] = interceptSql.apply((String) args[0]);
                    }
                    try {
                        return method.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    enum PrepareMode {
        WRAP_CONNECTION,
        RETURN_STATEMENT
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}))
    static class NativePrepareRouter implements Interceptor {

        private final PrepareMode mode;
        private String table;

        NativePrepareRouter(PrepareMode mode) {
            this.mode = mode;
        }

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            Connection connection = (Connection) invocation.getArgs()[0];
            if (mode == PrepareMode.RETURN_STATEMENT) {
                return connection.prepareStatement("insert into " + table + " values (?)");
            }
            invocation.getArgs()[0] = interceptPrepareStatement(
                    connection, sql -> sql.replace("t_executor_shard", table));
            return invocation.proceed();
        }
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "getBoundSql", args = {}))
    static class ObserveBoundSql implements Interceptor {

        private int calls;

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            calls++;
            return invocation.proceed();
        }
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "getBoundSql", args = {}))
    static class RenameLogicalTable implements Interceptor {

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            BoundSql sql = (BoundSql) invocation.proceed();
            PluginUtils.mpBoundSql(sql).sql(sql.getSql().replace("t_executor_alias", "t_executor_shard"));
            return sql;
        }
    }

    @Intercepts({
            @Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}),
            @Signature(type = StatementHandler.class, method = "parameterize", args = {Statement.class})})
    static class StatefulPreparation implements Interceptor {

        private int wrapperCount;
        private boolean prepared;

        @Override
        public Object plugin(Object target) {
            if (target instanceof StatementHandler) {
                wrapperCount++;
                return Plugin.wrap(target, new StatefulPreparation());
            }
            return target;
        }

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            if ("prepare".equals(invocation.getMethod().getName())) {
                Object statement = invocation.proceed();
                prepared = true;
                return statement;
            }
            if (!prepared) {
                throw new SQLException("prepare and parameterize used different plugin instances");
            }
            return invocation.proceed();
        }
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "parameterize", args = {Statement.class}))
    static class RejectFirstBinding implements Interceptor {

        private final List<Statement> statements = new ArrayList<>();

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            statements.add((Statement) invocation.getArgs()[0]);
            if (statements.size() == 1) {
                throw new SQLException("binding rejected");
            }
            return invocation.proceed();
        }
    }

    interface GeneratedKeyMapper {

        @Options(useGeneratedKeys = true, keyProperty = "id")
        @Insert("insert into t_executor_key_b(label) values (#{label})")
        void insertLabel(Map<String, Object> row);
    }

    @Override
    protected TransactionFactory transactionFactory() {
        return new JdbcTransactionFactory();
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "drop table if exists t_executor_shard", "create table t_executor_shard (id int primary key)",
                "drop table if exists t_executor_shard_01", "create table t_executor_shard_01 (id int primary key)",
                "drop table if exists t_executor_shard_02", "create table t_executor_shard_02 (id int primary key)");
    }

    interface CacheMapper {

        @Insert("insert into t_executor_tenant (id) values (#{id})")
        void insertTenant(int id);

        @Insert("insert into t_executor_shard values (#{id})")
        void insert(int id);

        @Insert("insert into t_executor_alias values (#{id})")
        void insertAlias(int id);

        @Insert("insert into t_executor_key_a(label) values (#{label})")
        void insertLabel(String label);

        @InterceptorIgnore(dynamicTableName = "true")
        @Insert("insert into t_executor_shard values (#{id})")
        void insertIgnored(int id);
    }
}

package com.baomidou.mybatisplus.test.batch;

import com.baomidou.mybatisplus.core.MapperBatchExecutor;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.batch.BatchMethod;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.ibatis.annotations.CacheNamespace;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.One;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.executor.BatchExecutor;
import org.apache.ibatis.executor.BatchResult;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.SimpleExecutor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.FetchType;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionManager;
import org.apache.ibatis.transaction.Transaction;
import org.apache.ibatis.transaction.TransactionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @author miemie
 * @since 2021-01-06
 */
@Tag("integration")
class BatchTest extends DbTestSupport<BatchTest.EntityMapper> {

    @Test
    void save() {
        doTestAutoCommitWithExecutor(ExecutorType.BATCH, i -> {
            int i1 = i.insert(new Entity("老王"));
            assertThat(i1).isEqualTo(BatchExecutor.BATCH_UPDATE_RETURN_VALUE);
            int i2 = i.insert(new Entity("老李"));
            assertThat(i2).isEqualTo(BatchExecutor.BATCH_UPDATE_RETURN_VALUE);
        });

        doTest(i -> {
            assertThat(i.selectCount(null)).isEqualTo(2);
        });
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void collectionAndEarlierWriteRollBackTogether(ExecutorType type) {
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            rows.insert(row(11));
            List<Entity> input = List.of(row(12), row(13));
            List<BatchResult> results = rows.insert(input);
            assertThat(results).singleElement().satisfies(result -> {
                assertThat(result.getParameterObjects()).containsExactlyElementsOf(input);
                assertThat(result.getUpdateCounts()).containsExactly(1, 1);
            });
            assertThat(rows.selectCount(null)).isEqualTo(3);
            assertThat(committedIds()).isEmpty();
            session.rollback();
            assertThat(rows.selectCount(null)).isZero();
        }
        assertThat(committedIds()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void collectionOnlyUsesCallerCommitAndRollback(ExecutorType type) {
        doTestAutoCommit(rows -> assertThat(rows.selectCount(null)).isZero());
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            assertThat(rows.selectCount(null)).isZero();
            List<Entity> input = List.of(row(1), row(2), row(3));
            List<BatchResult> results = rows.insert(input, 2);
            assertThat(results).extracting(r -> r.getUpdateCounts().length).containsExactly(2, 1);
            assertThat(results).flatExtracting(BatchResult::getParameterObjects).containsExactlyElementsOf(input);
            assertThat(rows.selectCount(null)).isEqualTo(3);
            assertThat(committedIds()).isEmpty();
            session.rollback();
            assertThat(rows.selectCount(null)).isZero();
            rows.insert(input);
            session.commit();
        }
        assertThat(committedIds()).containsExactly(1L, 2L, 3L);
        doTest(rows -> assertThat(rows.selectCount(null)).isEqualTo(3));
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void failureInSecondBatchCanBeRolledBack(ExecutorType type) {
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            assertThatThrownBy(() -> rows.insert(List.of(row(1), row(2), row(1)), 2))
                    .isInstanceOf(PersistenceException.class);
            session.rollback();
            assertThat(rows.selectCount(null)).isZero();
            rows.insert(row(4));
            session.commit();
        }
        assertThat(committedIds()).containsExactly(4L);
    }

    @Test
    void pluginsSeeConcreteExecutorsWhenCachingIsDisabled() {
        List<Class<?>> targets = new ArrayList<>();
        sqlSessionFactory.getConfiguration().setCacheEnabled(false);
        sqlSessionFactory.getConfiguration().addInterceptor(new Interceptor() {

            @Override
            public Object intercept(Invocation invocation) throws Throwable {
                return invocation.proceed();
            }

            @Override
            public Object plugin(Object target) {
                if (target instanceof Executor) {
                    targets.add(target.getClass());
                }
                return target;
            }
        });
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            EntityMapper rows = session.getMapper(mapper);
            rows.insert(List.of(row(1)));
            assertThat(rows.insert(row(2))).isEqualTo(1);
            session.rollback();
        }
        assertThat(targets).hasSize(2);
        assertThat(targets.get(0)).isEqualTo(SimpleExecutor.class);
        assertThat(BatchExecutor.class.isAssignableFrom(targets.get(1))).isTrue();
        assertThat(committedIds()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void subsequentCollectionWritesSeeUncommittedInsert(ExecutorType type) {
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            Entity record = row(1);
            rows.insert(List.of(record));
            record.setName("updated");
            assertThat(rows.updateById(List.of(record))).singleElement()
                    .satisfies(r -> assertThat(r.getUpdateCounts()).containsExactly(1));
            assertThat(rows.selectById(1).getName()).isEqualTo("updated");
            record.setName("upserted");
            rows.insertOrUpdate(List.of(record, row(2)));
            session.commit();
        }
        assertThat(committedIds()).containsExactly(1L, 2L);
        doTest(rows -> assertThat(rows.selectById(1).getName()).isEqualTo("upserted"));
    }

    @Test
    void autoCommitPublishesOnlyCompleteBatches() {
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            EntityMapper rows = session.getMapper(mapper);
            assertThatThrownBy(() -> rows.insert(List.of(row(1), row(2), row(3), row(3)), 2))
                    .isInstanceOf(PersistenceException.class);
            assertThat(committedIds()).containsExactly(1L, 2L);
        }
    }

    @Test
    void autoCommitInvalidatesCacheBeforeWriterCloses() {
        doTestAutoCommit(reader -> assertThat(reader.selectCount(null)).isZero());
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            session.getMapper(mapper).insert(List.of(row(1)));
            assertThat(committedIds()).containsExactly(1L);
            doTest(reader -> assertThat(reader.selectCount(null)).isOne());
        }
    }

    @Test
    void managedJdbcSessionRollsBackCollectionWrites() {
        SqlSessionManager manager = SqlSessionManager.newInstance(sqlSessionFactory);
        manager.startManagedSession();
        try {
            manager.getMapper(mapper).insert(List.of(row(1)));
            assertThat(manager.getMapper(mapper).selectCount(null)).isOne();
            manager.rollback();
        } finally {
            manager.close();
        }
        assertThat(committedIds()).isEmpty();
    }

    @Test
    void explicitFlushReturnsEarlierAndLaterCallerWritesExactlyOnce() {
        try (SqlSession session = sqlSession(ExecutorType.BATCH)) {
            EntityMapper rows = session.getMapper(mapper);
            Entity first = row(1), second = row(2), third = row(3), last = row(4);
            rows.insert(first);
            assertThat(rows.insert(List.of(second))).flatExtracting(BatchResult::getParameterObjects)
                    .containsExactly(second);
            rows.insert(List.of(third));
            rows.insert(last);
            assertThat(session.flushStatements()).flatExtracting(BatchResult::getParameterObjects)
                    .containsExactly(first, last);
            assertThat(session.flushStatements()).isEmpty();
            rows.insert(row(5));
            rows.insert(List.of(row(6)));
            session.rollback();
            assertThat(session.flushStatements()).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void nestedQueryFlushIsIncludedInCollectionResult(ExecutorType type) {
        QueryBeforeSecondInsert interceptor = new QueryBeforeSecondInsert();
        sqlSessionFactory.getConfiguration().addInterceptor(interceptor);
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            interceptor.mapper = rows;
            List<Entity> input = List.of(row(1), row(2));
            List<BatchResult> results = rows.insert(input);
            assertThat(interceptor.count).isEqualTo(1);
            assertThat(results).flatExtracting(BatchResult::getParameterObjects).containsExactlyElementsOf(input);
            assertThat(results).hasSize(2).allSatisfy(r -> assertThat(r.getUpdateCounts()).containsExactly(1));
            assertThat(rows.selectCount(null)).isEqualTo(2);
            session.commit();
        }
        doTest(reader -> assertThat(reader.selectCount(null)).isEqualTo(2));
    }

    @Intercepts(@Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}))
    private static class QueryBeforeSecondInsert implements Interceptor {

        EntityMapper mapper;
        long count;
        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            if (((Entity) invocation.getArgs()[1]).getId() == 2L) {
                count = mapper.selectCount(null);
            }
            return invocation.proceed();
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void failedParameterBindingClosesStatementAndLeavesSessionUsable(ExecutorType type) throws SQLException {
        FailFirstBinding interceptor = new FailFirstBinding();
        sqlSessionFactory.getConfiguration().addInterceptor(interceptor);
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            assertThatThrownBy(() -> rows.insert(List.of(row(1)))).hasRootCauseMessage("binding failed");
            session.rollback();
            assertThat(interceptor.statement.isClosed()).isTrue();
            assertThat(session.getConnection().isClosed()).isFalse();
            rows.insert(List.of(row(2)));
            session.commit();
        }
        assertThat(committedIds()).containsExactly(2L);
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "parameterize", args = Statement.class))
    private static class FailFirstBinding implements Interceptor {

        Statement statement;
        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            if (statement == null) {
                statement = (Statement) invocation.getArgs()[0];
                throw new SQLException("binding failed");
            }
            return invocation.proceed();
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutorType.class)
    void callbackWritesKeepCallerExecutorAndSeparateResults(ExecutorType type) {
        try (SqlSession session = sqlSession(type)) {
            EntityMapper rows = session.getMapper(mapper);
            Entity ordinary = row(1), collection = row(2);
            List<BatchResult> results = rows.insertOrUpdate(List.of(collection), (queries, item) -> {
                assertThat(rows.insert(ordinary))
                        .isEqualTo(type == ExecutorType.BATCH ? BatchExecutor.BATCH_UPDATE_RETURN_VALUE : 1);
                return true;
            });
            assertThat(results).flatExtracting(BatchResult::getParameterObjects).containsExactly(collection);
            if (type == ExecutorType.BATCH) {
                assertThat(session.flushStatements()).flatExtracting(BatchResult::getParameterObjects)
                        .containsExactly(ordinary);
            }
            session.rollback();
        }
        assertThat(committedIds()).isEmpty();
    }

    @Test
    void explicitFlushUsesPluginResult() {
        sqlSessionFactory.getConfiguration().addInterceptor(new FilterFlush());
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            assertThat(session.getMapper(mapper).insert(List.of(row(1)))).isEmpty();
            session.commit();
        }
        assertThat(committedIds()).containsExactly(1L);
    }

    @Intercepts(@Signature(type = Executor.class, method = "flushStatements", args = {}))
    private static class FilterFlush implements Interceptor {

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            invocation.proceed();
            return List.of();
        }
    }

    @Test
    void predicateSeesCompletedGroupsAndQueryFlushesInOrder() {
        List<Entity> input = List.of(row(1), row(2), row(3));
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            List<BatchResult> results = session.getMapper(mapper).insertOrUpdate(input, (queries, item) -> {
                if (item.getId() == 2) {
                    queries.selectList(mapper.getName() + ".selectById", 1L);
                }
                assertThat(queries.getResultBatchList()).flatExtracting(BatchResult::getParameterObjects)
                        .containsExactlyElementsOf(input.subList(0, item.getId().intValue() - 1));
                return true;
            }, 2);
            assertThat(results).flatExtracting(BatchResult::getParameterObjects).containsExactlyElementsOf(input);
        }
    }

    @Test
    void predicateLazyResultLoadsAfterSessionCloses() {
        sqlSessionFactory.getConfiguration().setCacheEnabled(false);
        sqlSessionFactory.getConfiguration().setLazyLoadingEnabled(true);
        sqlSessionFactory.getConfiguration().addMapper(LazyMapper.class);
        AtomicReference<LazyEntity> selected = new AtomicReference<>();
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            EntityMapper rows = session.getMapper(mapper);
            rows.insert(row(1));
            session.commit();
            rows.insertOrUpdate(List.of(row(2)), (queries, item) -> {
                selected.set(queries.selectOne(LazyMapper.class.getName() + ".find", 1L));
                return true;
            });
            session.commit();
        }
        assertThat(selected.get().getName()).isEqualTo("row-1");
    }

    public static class LazyEntity {

        public Long id;
        private String name;
        public String getName() {
            return name;
        }
        public void setName(String name) {
            this.name = name;
        }
    }

    public interface LazyMapper {

        @Select("select id from entity where id = #{id}")
        @Results({@Result(property = "id", column = "id"),
                @Result(property = "name", column = "id", one = @One(select = "lookup", fetchType = FetchType.LAZY))})
        LazyEntity find(long id);

        @Select("select name from entity where id = #{id}")
        String lookup(long id);
    }

    @Test
    void collectionUsesConfiguredBatchExecutorFactory() {
        List<ExecutorType> updates = new ArrayList<>();
        MybatisConfiguration config = new MybatisConfiguration(sqlSessionFactory.getConfiguration().getEnvironment()) {

            @Override
            public Executor newExecutor(Transaction tx, ExecutorType type) {
                if (type == ExecutorType.BATCH) {
                    return new BatchExecutor(this, tx) {

                        @Override
                        public int doUpdate(MappedStatement statement, Object parameter) throws SQLException {
                            updates.add(type);
                            return super.doUpdate(statement, parameter);
                        }
                    };
                }
                return super.newExecutor(tx, type);
            }
        };
        config.addMapper(mapper);
        try (SqlSession session = new MybatisSqlSessionFactoryBuilder().build(config)
                .openSession(ExecutorType.SIMPLE)) {
            session.getMapper(mapper).insert(List.of(row(1)));
            session.rollback();
        }
        assertThat(updates).containsExactly(ExecutorType.BATCH);
        assertThat(committedIds()).isEmpty();
    }

    @CacheNamespace(readWrite = false)
    public interface DetailMapper extends BaseMapper<Entity> {

        @Override
        @Insert("insert into batch_detail(id) values(#{id})")
        int insert(Entity row);

        @Select("select count(*) from batch_detail")
        long countDetails();
    }

    @Intercepts(@Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}))
    private static class RouteInsert implements Interceptor {

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            MappedStatement ms = (MappedStatement) invocation.getArgs()[0];
            if (ms.getId().equals(EntityMapper.class.getName() + ".insert")) {
                invocation.getArgs()[0] = ms.getConfiguration()
                        .getMappedStatement(DetailMapper.class.getName() + ".insert");
            }
            return invocation.proceed();
        }
    }

    @Test
    void pluginRoutedWriteInvalidatesDestinationCacheAtCommit() {
        jdbcTemplate.execute("create table batch_detail (id bigint primary key)");
        try {
            sqlSessionFactory.getConfiguration().addMapper(DetailMapper.class);
            sqlSessionFactory.getConfiguration().addInterceptor(new RouteInsert());
            try (SqlSession reader = sqlSession(ExecutorType.SIMPLE)) {
                assertThat(reader.getMapper(DetailMapper.class).countDetails()).isZero();
                reader.commit();
            }
            try (SqlSession writer = sqlSession(ExecutorType.SIMPLE)) {
                EntityMapper rows = writer.getMapper(mapper);
                rows.insert(List.of(row(1)));
                assertThat(writer.getMapper(DetailMapper.class).countDetails()).isOne();
                try (SqlSession reader = sqlSession(ExecutorType.SIMPLE)) {
                    assertThat(reader.getMapper(DetailMapper.class).countDetails()).isZero();
                }
                writer.rollback();
                assertThat(writer.getMapper(DetailMapper.class).countDetails()).isZero();
                rows.insert(List.of(row(2)));
                writer.commit();
            }
            assertThat(jdbcTemplate.queryForList("select id from batch_detail", Long.class)).containsExactly(2L);
            try (SqlSession reader = sqlSession(ExecutorType.SIMPLE)) {
                assertThat(reader.getMapper(DetailMapper.class).countDetails()).isOne();
            }
        } finally {
            jdbcTemplate.execute("drop table batch_detail");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void lazyPredicateReadFlushesPreviousCollectionWrite(boolean cacheEnabled) {
        sqlSessionFactory.getConfiguration().setCacheEnabled(cacheEnabled);
        sqlSessionFactory.getConfiguration().setLazyLoadingEnabled(true);
        sqlSessionFactory.getConfiguration().addMapper(LazyMapper.class);
        doTestAutoCommit(rows -> rows.insert(row(1)));
        AtomicReference<LazyEntity> selected = new AtomicReference<>();
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            Entity update = row(1);
            update.setName("changed");
            session.getMapper(mapper).insertOrUpdate(List.of(update, row(2)), (queries, item) -> {
                if (item == update) {
                    selected.set(queries.selectOne(LazyMapper.class.getName() + ".find", 1L));
                    return false;
                }
                assertThat(selected.get().getName()).isEqualTo("changed");
                return true;
            });
            session.rollback();
        }
        assertThat(committedIds()).containsExactly(1L);
    }

    @Intercepts(@Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}))
    private static class InsertDetailAfterParent implements Interceptor {

        DetailMapper details;

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            Object result = invocation.proceed();
            MappedStatement ms = (MappedStatement) invocation.getArgs()[0];
            if (ms.getId().equals(EntityMapper.class.getName() + ".insert")) {
                details.insert(List.of((Entity) invocation.getArgs()[1]));
            }
            return result;
        }
    }

    @Test
    void reentrantCollectionFlushesQueuedParentBeforeForeignKeyInsert() {
        jdbcTemplate.execute("create table batch_detail (id bigint primary key references entity(id))");
        try {
            sqlSessionFactory.getConfiguration().addMapper(DetailMapper.class);
            InsertDetailAfterParent interceptor = new InsertDetailAfterParent();
            sqlSessionFactory.getConfiguration().addInterceptor(interceptor);
            try (SqlSession session = sqlSession(ExecutorType.BATCH)) {
                interceptor.details = session.getMapper(DetailMapper.class);
                Entity parent = row(7);
                session.getMapper(mapper).insert(parent);
                assertThat(session.flushStatements()).flatExtracting(BatchResult::getParameterObjects)
                        .containsExactly(parent);
                session.commit();
            }
            assertThat(jdbcTemplate.queryForList("select id from batch_detail", Long.class)).containsExactly(7L);
        } finally {
            jdbcTemplate.execute("drop table batch_detail");
        }
    }

    public interface AliasMapper {

        String PREFIX = "<script>insert into entity(id) values <foreach item='id' separator=',' collection='";
        String SUFFIX = "'>(#{id})</foreach></script>";

        @Insert(PREFIX + "list" + SUFFIX)
        void list(List<Long> ids);

        @Insert(PREFIX + "collection" + SUFFIX)
        void collection(Set<Long> ids);

        @Insert(PREFIX + "array" + SUFFIX)
        void array(long[] ids);
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "collection", "array"})
    void convertedBatchParametersKeepMybatisAliases(String alias) {
        sqlSessionFactory.getConfiguration().addMapper(AliasMapper.class);
        BatchMethod<Long> method = new BatchMethod<>(AliasMapper.class.getName() + "." + alias, id -> {
            if ("list".equals(alias))
                return List.of(id);
            if ("collection".equals(alias))
                return Set.of(id);
            return new long[]{id};
        });
        try (SqlSession session = sqlSession(ExecutorType.SIMPLE)) {
            assertThat(MapperBatchExecutor.execute(session, List.of(7L), method, 1)).singleElement()
                    .satisfies(result -> assertThat(result.getUpdateCounts()).containsExactly(1));
            session.commit();
        }
        assertThat(committedIds()).containsExactly(7L);
    }

    private List<Long> committedIds() {
        return jdbcTemplate.queryForList("select id from entity order by id", Long.class);
    }

    private Entity row(long id) {
        Entity entity = new Entity("row-" + id);
        entity.setId(id);
        return entity;
    }

    @Override
    protected TransactionFactory transactionFactory() {
        return new JdbcTransactionFactory();
    }

    @Override
    protected List<String> tableSql() {
        return Arrays.asList("drop table if exists entity", """
                CREATE TABLE IF NOT EXISTS entity (
                    id BIGINT NOT NULL,
                    name VARCHAR(30) NULL DEFAULT NULL,
                    PRIMARY KEY (id)
                )
                """);
    }

    @CacheNamespace(readWrite = false)
    public interface EntityMapper extends BaseMapper<Entity> {
    }

    @Data
    @NoArgsConstructor
    public static class Entity {

        private Long id;

        private String name;

        public Entity(String name) {
            this.name = name;
        }
    }
}

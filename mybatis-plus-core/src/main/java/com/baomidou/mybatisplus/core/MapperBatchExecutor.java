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
package com.baomidou.mybatisplus.core;

import com.baomidou.mybatisplus.core.batch.BatchMethod;
import com.baomidou.mybatisplus.core.batch.BatchSqlSession;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.MybatisBatchUtils;
import com.baomidou.mybatisplus.core.toolkit.MybatisUtils;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import lombok.experimental.Delegate;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.exceptions.ExceptionFactory;
import org.apache.ibatis.executor.BatchExecutor;
import org.apache.ibatis.executor.BatchResult;
import org.apache.ibatis.executor.CachingExecutor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.ReuseExecutor;
import org.apache.ibatis.executor.SimpleExecutor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.InterceptorChain;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.ParamNameResolver;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionManager;
import org.apache.ibatis.session.defaults.DefaultSqlSession;
import org.apache.ibatis.transaction.Transaction;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;

/** Runs mapper collection writes through the owning JDBC session and its transaction cache. */
public final class MapperBatchExecutor implements Executor {

    private static final Object CACHE_INVALIDATION = new Object();

    @Delegate
    private final Executor executor;
    private final Executor ownerCache;
    private final boolean batchSession;
    private CollectionScope active;
    private final List<BatchResult> deferredResults = new ArrayList<>();

    MapperBatchExecutor(Configuration configuration, Transaction transaction, ExecutorType type,
            InterceptorChain interceptors) {
        Executor base;
        if (type == ExecutorType.BATCH) {
            base = new BatchExecutor(configuration, transaction);
        } else if (type == ExecutorType.REUSE) {
            base = new ReuseExecutor(configuration, transaction);
        } else {
            base = new SimpleExecutor(configuration, transaction);
        }
        batchSession = type == ExecutorType.BATCH;
        // Both write paths invalidate the same transaction cache. Only the actual entity reaches plugins.
        Executor dispatch = new WriteDelegate(base);
        ownerCache = configuration.isCacheEnabled() ? new CachingExecutor(dispatch) : dispatch;
        Executor reads = configuration.isCacheEnabled() ? ownerCache : base;
        // ResultLoader calls this inner executor directly, including after the original query has returned.
        base.setExecutorWrapper(new NestedQueryExecutor(reads));
        executor = (Executor) interceptors.pluginAll(reads);
    }

    private static MapperBatchExecutor owner(SqlSession session) {
        if (session instanceof SqlSessionManager && ((SqlSessionManager) session).isManagedSessionStarted()) {
            // SqlSessionManager exposes the managed session's lifetime, but not the session itself.
            ThreadLocal<?> local = (ThreadLocal<?>) PluginUtils.getMetaObject(session).getValue("localSqlSession");
            session = (SqlSession) local.get();
        }
        if (session instanceof DefaultSqlSession) {
            MetaObject metadata = PluginUtils.getMetaObject(session);
            if (Boolean.FALSE.equals(metadata.getValue("autoCommit"))) {
                Object executor = metadata.getValue("executor");
                if (executor instanceof MapperBatchExecutor) {
                    return (MapperBatchExecutor) executor;
                }
            }
        }
        return null;
    }

    public static <T> List<BatchResult> execute(SqlSession session, Collection<T> entities, BatchMethod<T> method,
            int batchSize) {
        MapperBatchExecutor owner = owner(session);
        if (owner == null) {
            return MybatisBatchUtils.execute(MybatisUtils.getSqlSessionFactory(session), entities, method, batchSize);
        }
        return owner.collect(session, CollectionUtils.split(entities, batchSize), (queries, entity) -> method);
    }

    public static <T> List<BatchResult> saveOrUpdate(SqlSession session, Collection<T> entities, BatchMethod<T> insert,
            BiPredicate<BatchSqlSession, T> predicate, BatchMethod<T> update, int batchSize) {
        MapperBatchExecutor owner = owner(session);
        if (owner == null) {
            return MybatisBatchUtils.saveOrUpdate(
                    MybatisUtils.getSqlSessionFactory(session), entities, insert, predicate, update, batchSize);
        }
        return owner.collect(
                session, CollectionUtils.split(entities, batchSize),
                (queries, entity) -> predicate.test(queries, entity) ? insert : update);
    }

    private <T> List<BatchResult> collect(SqlSession session, List<List<T>> groups,
            BiFunction<BatchSqlSession, T, BatchMethod<T>> methodFor) {
        if (groups.isEmpty()) {
            return new ArrayList<>();
        }
        flushCollection();
        flushCallerBatch();
        CollectionScope previous = active;
        try (CollectionScope scope = new CollectionScope(session, this)) {
            active = scope;
            for (List<T> group : groups) {
                for (T entity : group) {
                    BatchMethod<T> method = methodFor.apply(scope.queries, entity);
                    Object parameter = method.getParameterConvert() == null
                            ? entity
                            : method.getParameterConvert().convert(entity);
                    // The session records dirty state; the marker routes only this write to the collection.
                    session.update(method.getStatementId(), new CollectionWrite(scope, parameter));
                }
                scope.queries.flushStatements();
            }
            return scope.queries.getResultBatchList();
        } finally {
            active = previous;
        }
    }

    private void flushCollection() {
        if (active != null && active.transaction.pending) {
            active.queries.flushStatements();
        }
    }

    private void flushCallerBatch() {
        if (batchSession) {
            try {
                deferredResults.addAll(executor.flushStatements());
            } catch (SQLException e) {
                throw ExceptionFactory.wrapException("Error flushing caller's batch", e);
            }
        }
    }

    @Override
    public int update(MappedStatement ms, Object parameter) throws SQLException {
        if (parameter instanceof CollectionWrite) {
            CollectionWrite write = (CollectionWrite) parameter;
            write.scope.transaction.pending = true;
            Object argument = ParamNameResolver.wrapToMapIfCollection(write.parameter, null);
            return write.scope.batch.update(ms, argument);
        }
        flushCollection();
        int count = executor.update(ms, parameter);
        if (active != null) {
            flushCallerBatch();
        }
        return count;
    }

    void invalidateOwnerCache(MappedStatement ms) throws SQLException {
        ownerCache.clearLocalCache();
        ownerCache.update(ms, CACHE_INVALIDATION);
    }

    @Override
    public <E> List<E> query(MappedStatement ms, Object parameter, RowBounds bounds, ResultHandler handler)
            throws SQLException {
        flushCollection();
        return executor.query(ms, parameter, bounds, handler);
    }

    @Override
    public <E> List<E> query(MappedStatement ms, Object parameter, RowBounds bounds, ResultHandler handler,
            CacheKey key, BoundSql sql) throws SQLException {
        flushCollection();
        return executor.query(ms, parameter, bounds, handler, key, sql);
    }

    @Override
    public <E> Cursor<E> queryCursor(MappedStatement ms, Object parameter, RowBounds bounds) throws SQLException {
        flushCollection();
        return executor.queryCursor(ms, parameter, bounds);
    }

    @Override
    public List<BatchResult> flushStatements() throws SQLException {
        flushCollection();
        List<BatchResult> flushed = executor.flushStatements();
        if (deferredResults.isEmpty()) {
            return flushed;
        }
        List<BatchResult> ordered = new ArrayList<>(deferredResults);
        deferredResults.clear();
        ordered.addAll(flushed);
        return ordered;
    }

    @Override
    public void commit(boolean required) throws SQLException {
        flushCollection();
        executor.commit(required);
        deferredResults.clear();
    }

    @Override
    public void rollback(boolean required) throws SQLException {
        try {
            if (active != null) {
                active.batch.rollback(false);
                active.transaction.pending = false;
            }
        } finally {
            deferredResults.clear();
            executor.rollback(required);
        }
    }

    @Override
    public void close(boolean forceRollback) {
        deferredResults.clear();
        executor.close(forceRollback);
    }

    private static final class CollectionScope implements AutoCloseable {

        private final Executor batch;
        private final MapperCollectionBatch.BorrowedTransaction transaction;
        private final BatchSqlSession queries;
        private final SqlSession batchSession;

        CollectionScope(SqlSession session, MapperBatchExecutor owner) {
            queries = new BatchSqlSession(session, this::flush);
            transaction = new MapperCollectionBatch.BorrowedTransaction(owner, queries.getResultBatchList());
            Configuration configuration = session.getConfiguration();
            batch = configuration.newExecutor(transaction, ExecutorType.BATCH);
            batchSession = new DefaultSqlSession(configuration, batch);
        }

        private List<BatchResult> flush() {
            transaction.pending = false;
            transaction.explicitFlush = true;
            try {
                return batchSession.flushStatements();
            } finally {
                transaction.explicitFlush = false;
            }
        }

        @Override
        public void close() {
            batch.close(true);
        }
    }

    private static final class CollectionWrite {

        private final CollectionScope scope;
        private final Object parameter;

        CollectionWrite(CollectionScope scope, Object parameter) {
            this.scope = scope;
            this.parameter = parameter;
        }
    }

    private final class NestedQueryExecutor implements Executor {

        @Delegate
        private final Executor reads;

        NestedQueryExecutor(Executor reads) {
            this.reads = reads;
        }

        @Override
        public <E> List<E> query(MappedStatement ms, Object parameter, RowBounds bounds, ResultHandler handler,
                CacheKey key, BoundSql sql) throws SQLException {
            flushCollection();
            return reads.query(ms, parameter, bounds, handler, key, sql);
        }
    }

    private static final class WriteDelegate implements Executor {

        @Delegate
        private final Executor owner;

        WriteDelegate(Executor owner) {
            this.owner = owner;
        }

        @Override
        public int update(MappedStatement ms, Object parameter) throws SQLException {
            if (parameter == CACHE_INVALIDATION) {
                // The owner only records cache invalidation; the configured batch executor issues the SQL.
                return 0;
            }
            return owner.update(ms, parameter);
        }
    }
}

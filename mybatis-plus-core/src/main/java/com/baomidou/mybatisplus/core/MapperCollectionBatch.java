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

import lombok.experimental.Delegate;
import org.apache.ibatis.executor.BatchExecutor;
import org.apache.ibatis.executor.BatchResult;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.transaction.Transaction;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** Collects explicit flushes and those performed internally by BatchExecutor before a query. */
final class MapperCollectionBatch extends BatchExecutor {

    private final BorrowedTransaction borrowed;

    MapperCollectionBatch(Configuration configuration, BorrowedTransaction borrowed) {
        super(configuration, borrowed);
        this.borrowed = borrowed;
    }

    @Override
    public List<BatchResult> doFlushStatements(boolean rollback) throws SQLException {
        List<BatchResult> flushed = super.doFlushStatements(rollback);
        if (!rollback && !borrowed.explicitFlush) {
            borrowed.results.addAll(flushed);
        }
        return flushed;
    }

    /** A collection executor may be closed independently of the owning session. */
    static final class BorrowedTransaction implements Transaction {

        private final MapperBatchExecutor owner;
        private final List<BatchResult> results;
        boolean explicitFlush;
        boolean pending;

        BorrowedTransaction(MapperBatchExecutor owner, List<BatchResult> results) {
            this.owner = owner;
            this.results = results;
        }

        @Override
        public Connection getConnection() throws SQLException {
            return owner.getTransaction().getConnection();
        }
        @Override
        public Integer getTimeout() throws SQLException {
            return owner.getTransaction().getTimeout();
        }
        @Override
        public void commit() {
        }
        @Override
        public void rollback() {
        }
        @Override
        public void close() {
        }
    }

    static final class BindingHandler implements StatementHandler {

        @Delegate
        private final StatementHandler delegate;
        private final BorrowedTransaction transaction;
        private final MappedStatement mappedStatement;
        private boolean newlyPrepared;

        BindingHandler(StatementHandler delegate, MappedStatement mappedStatement, BorrowedTransaction transaction) {
            this.delegate = delegate;
            this.mappedStatement = mappedStatement;
            this.transaction = transaction;
        }

        @Override
        public void batch(Statement statement) throws SQLException {
            delegate.batch(statement);
            // Executor plugins may have replaced the mapped statement before this handler was created.
            transaction.pending = true;
            transaction.owner.invalidateOwnerCache(mappedStatement);
        }

        @Override
        public Statement prepare(Connection connection, Integer timeout) throws SQLException {
            Statement statement = delegate.prepare(connection, timeout);
            newlyPrepared = true;
            return statement;
        }

        @Override
        public void parameterize(Statement statement) throws SQLException {
            try {
                delegate.parameterize(statement);
            } catch (SQLException | RuntimeException | Error failure) {
                // BatchExecutor only registers a new statement after binding succeeds.
                if (newlyPrepared) {
                    try {
                        statement.close();
                    } catch (SQLException closeFailure) {
                        failure.addSuppressed(closeFailure);
                    }
                }
                throw failure;
            }
        }
    }
}

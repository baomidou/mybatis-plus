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
package com.baomidou.mybatisplus.extension.plugins;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import org.apache.ibatis.executor.BatchExecutor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.ReuseExecutor;
import org.apache.ibatis.executor.statement.RoutingStatementHandler;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.ExceptionUtil;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.transaction.Transaction;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 在 MyBatis 比较写语句之前解析可确定的物理表，同时保留原生执行器的绑定、批处理和刷新生命周期。
 * <p>
 * 独立准备语句依赖 MyBatis 3.5.19 的 BatchExecutor.currentStatement 和 ReuseExecutor.statementMap。
 * 升级时需复核这两个字段及其复用逻辑。字段访问失败时应中止写入，继续执行可能复用上一张物理表的语句。
 */
@Intercepts({@Signature(type = StatementHandler.class, method = "getBoundSql", args = {}),
        @Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class})})
final class ReusableWriteHandler implements Interceptor {

    private static final ThreadLocal<Write> CURRENT = new ThreadLocal<>();

    // 只有能确认 prepare 的实现不会改变 JDBC 上下文时，才能用物理 SQL 作为复用键。
    private static final ClassValue<Boolean> SQL_ONLY_PREPARE = new ClassValue<Boolean>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Class<?> implementation = type
                        .getMethod("beforePrepare", StatementHandler.class, Connection.class, Integer.class)
                        .getDeclaringClass();
                return implementation == InnerInterceptor.class
                        || implementation == DynamicTableNameInnerInterceptor.class;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    };

    private final StatementHandler raw;
    private final PluginUtils.MPStatementHandler handler;
    private final List<DynamicTableNameInnerInterceptor> routers;
    private BoundSql key;
    private Throwable failure;

    private ReusableWriteHandler(StatementHandler raw, PluginUtils.MPStatementHandler handler,
            List<DynamicTableNameInnerInterceptor> routers) {
        this.raw = raw;
        this.handler = handler;
        this.routers = routers;
    }

    static Object wrap(StatementHandler target, MybatisPlusInterceptor owner) {
        StatementHandler chain = (StatementHandler) Plugin.wrap(target, owner);
        Write write = CURRENT.get();
        if (write == null || owner != write.owner) {
            return chain;
        }

        List<DynamicTableNameInnerInterceptor> routers = new ArrayList<>();
        boolean known = true;
        // 从实际代理链收集路由器，自定义工厂也可能在 pluginAll 之前装入 prepare 插件。
        StatementHandler raw = chain;
        while (Proxy.isProxyClass(raw.getClass()) && Proxy.getInvocationHandler(raw) instanceof Plugin) {
            MetaObject proxy = PluginUtils.getMetaObject(Proxy.getInvocationHandler(raw));
            Interceptor plugin = (Interceptor) proxy.getValue("interceptor");
            raw = (StatementHandler) proxy.getValue("target");
            if (plugin.getClass() == MybatisPlusInterceptor.class) {
                MybatisPlusInterceptor mp = (MybatisPlusInterceptor) plugin;
                for (InnerInterceptor inner : mp.getInterceptors()) {
                    known &= SQL_ONLY_PREPARE.get(inner.getClass());
                    if (inner instanceof DynamicTableNameInnerInterceptor) {
                        routers.add((DynamicTableNameInnerInterceptor) inner);
                    }
                }
            } else if (interceptsPreparation(plugin, false)) {
                // 内层 getBoundSql 在计算复用键时已经返回，prepare 则可能在缓存命中时被跳过。
                known = false;
            }
        }
        if (!(raw instanceof RoutingStatementHandler)) {
            return chain;
        }
        PluginUtils.MPStatementHandler handler = PluginUtils.mpStatementHandler(raw);
        Executor executor = handler.executor();
        if (handler.mappedStatement() != write.ms
                || (!(executor instanceof BatchExecutor) && !(executor instanceof ReuseExecutor))) {
            return chain;
        }
        List<Interceptor> plugins = write.ms.getConfiguration().getInterceptors();
        for (int i = plugins.lastIndexOf(owner) + 1; i < plugins.size(); i++) {
            // 外层 StatementHandler 插件还可以在 getBoundSql 返回后改 SQL，或在 prepare 时换连接。
            if (mayWrapStatement(plugins.get(i))) {
                known = false;
            }
        }
        known &= raw.getClass() == RoutingStatementHandler.class;
        if (!known) {
            write.independent(executor);
        }
        return Plugin.wrap(chain, new ReusableWriteHandler(raw, handler, known ? routers : null));
    }

    private static boolean mayWrapStatement(Interceptor plugin) {
        try {
            if (plugin.getClass().getMethod("plugin", Object.class).getDeclaringClass() != Interceptor.class) {
                return true;
            }
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        return interceptsPreparation(plugin, true);
    }

    private static boolean interceptsPreparation(Interceptor plugin, boolean outside) {
        Intercepts intercepts = plugin.getClass().getAnnotation(Intercepts.class);
        if (intercepts != null) {
            for (Signature signature : intercepts.value()) {
                if (signature.type() == StatementHandler.class && ("prepare".equals(signature.method())
                        || (outside && "getBoundSql".equals(signature.method())))) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (failure != null) {
            throw failure;
        }
        try {
            if (invocation.getArgs() != null) {
                if (key == null) {
                    return invocation.proceed();
                }
                // 参与 prepare 的只有已执行过的 MP 钩子。实际 JDBC prepare 仍由执行器在未命中时调用。
                return raw.prepare((Connection) invocation.getArgs()[0], (Integer) invocation.getArgs()[1]);
            }
            BoundSql original = (BoundSql) invocation.proceed();
            if (routers == null) {
                return original;
            }
            if (key == null) {
                Transaction tx = handler.executor().getTransaction();
                Connection connection = tx.getConnection();
                Integer timeout = tx.getTimeout();
                for (DynamicTableNameInnerInterceptor inner : routers) {
                    inner.beforePrepare(raw, connection, timeout);
                }
                BoundSql sql = handler.boundSql();
                if (handler.executor() instanceof ReuseExecutor) {
                    // REUSE 只以字符串为键。隔离不同 Mapper 的 generated keys、statementType 等准备选项。
                    // 空字符分隔 Mapper ID 和物理 SQL，仅用于缓存比较。JDBC prepare 使用 handler 内的物理 SQL。
                    MappedStatement ms = handler.mappedStatement();
                    key = new BoundSql(ms.getConfiguration(), ms.getId() + '\0' + sql.getSql(),
                            sql.getParameterMappings(), sql.getParameterObject());
                    sql.getAdditionalParameters().forEach(key::setAdditionalParameter);
                } else {
                    key = sql;
                }
            }
            return key;
        } catch (Throwable cause) {
            failure = ExceptionUtil.unwrapThrowable(cause);
            throw failure;
        }
    }

    static Object update(Invocation invocation, MappedStatement ms, MybatisPlusInterceptor owner) throws Throwable {
        MybatisPlusInterceptor last = null;
        boolean dynamic = false;
        for (Interceptor plugin : ms.getConfiguration().getInterceptors()) {
            if (plugin instanceof MybatisPlusInterceptor) {
                last = (MybatisPlusInterceptor) plugin;
                dynamic |= last.getInterceptors().stream().anyMatch(DynamicTableNameInnerInterceptor.class::isInstance);
            }
        }
        if (!dynamic || owner != last) {
            return invocation.proceed();
        }
        Write parent = CURRENT.get();
        Write write = new Write(ms, owner);
        CURRENT.set(write);
        try (Write ignored = write) {
            return invocation.proceed();
        } finally {
            restore(parent);
        }
    }

    static Object query(MybatisPlusInterceptor owner, Invocation invocation) throws Throwable {
        Write parent = CURRENT.get();
        if (parent == null) {
            return owner.interceptPlugins(invocation);
        }
        CURRENT.remove();
        try {
            return owner.interceptPlugins(invocation);
        } finally {
            restore(parent);
        }
    }

    private static void restore(Write parent) {
        if (parent == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(parent);
            // 外层的 getBoundSql 插件可在返回前嵌套写入，届时原生 BATCH 的当前分组可能已经改变。
            parent.invalidateBatchMatch();
        }
    }

    private static final class Write implements AutoCloseable {

        final MappedStatement ms;
        final MybatisPlusInterceptor owner;
        MetaObject batch;
        IndependentStatements reuse;
        List<Statement> statements;
        boolean awaitingStatement;

        Write(MappedStatement ms, MybatisPlusInterceptor owner) {
            this.ms = ms;
            this.owner = owner;
        }

        @SuppressWarnings("unchecked")
        void independent(Executor executor) {
            MetaObject fields = PluginUtils.getMetaObject(executor);
            if (executor instanceof BatchExecutor) {
                batch = fields;
            } else {
                Map<String, Statement> existing = (Map<String, Statement>) fields.getValue("statementMap");
                if (existing instanceof IndependentStatements) {
                    reuse = (IndependentStatements) existing;
                } else {
                    reuse = new IndependentStatements(existing);
                    fields.setValue("statementMap", reuse);
                }
            }
            // 在工厂创建 handler 时即禁用此次复用，外层原生插件可以直接返回 BoundSql。
            awaitingStatement = true;
            invalidateBatchMatch();
        }

        void invalidateBatchMatch() {
            if (batch != null) {
                batch.setValue("currentStatement", null);
            }
        }

        @Override
        public void close() throws SQLException {
            invalidateBatchMatch();
            if (statements != null) {
                SQLException failure = null;
                for (Statement statement : statements) {
                    try {
                        statement.close();
                    } catch (SQLException e) {
                        if (failure == null) {
                            failure = e;
                        } else {
                            failure.addSuppressed(e);
                        }
                    }
                }
                if (failure != null) {
                    throw failure;
                }
            }
        }
    }

    /** 原生 REUSE 继续管理普通语句。无法确定目标的写入只在当前 update 内持有自己的 Statement。 */
    private static final class IndependentStatements extends AbstractMap<String, Statement> {

        private final Map<String, Statement> cached;

        IndependentStatements(Map<String, Statement> cached) {
            this.cached = cached;
        }

        @Override
        public Set<Entry<String, Statement>> entrySet() {
            return cached.entrySet();
        }

        @Override
        public Statement get(Object key) {
            Write write = CURRENT.get();
            return write != null && write.reuse == this && write.awaitingStatement ? null : cached.get(key);
        }

        @Override
        public Statement put(String key, Statement value) {
            Write write = CURRENT.get();
            if (write != null && write.reuse == this && write.awaitingStatement) {
                if (write.statements == null) {
                    write.statements = new ArrayList<>();
                }
                write.statements.add(value);
                write.awaitingStatement = false;
                return null;
            }
            return cached.put(key, value);
        }
    }
}

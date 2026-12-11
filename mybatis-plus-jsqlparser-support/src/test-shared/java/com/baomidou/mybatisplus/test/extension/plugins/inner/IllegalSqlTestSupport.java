package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.parser.JsqlParserSupport;
import com.baomidou.mybatisplus.extension.plugins.inner.IllegalSQLInnerInterceptor;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link IllegalSQLInnerInterceptor} 用例基类。
 * <p>
 * 该拦截器判定“是否用到索引”要读 {@link DatabaseMetaData}，这里用 {@link org.mockito.Mockito} 伪造一个 catalog 为 {@link #CATALOG}、schema 为
 * {@link #SCHEMA} 的库：{@code item} / {@code order} 在 {@code (a, b)} 上有联合索引， 元数据按最左原则只暴露 {@code a}。用例不依赖真实数据库连接。
 * <p>
 * catalog 与 schema 只是连接的默认值，不出现在用例 SQL 里；表名限定符如何映射到 {@code getIndexInfo} 由
 * {@code IllegalSQLInnerInterceptorCatalogTest} 直接断言参数。
 *
 * @author miemie
 * @since 2022-04-11
 */
abstract class IllegalSqlTestSupport extends InnerInterceptorTestSupport {

    /**
     * 连接默认的 catalog，拦截器在表名不带 catalog 时用它兜底。
     */
    private static final String CATALOG = "db";

    /**
     * 连接默认的 schema，拦截器在表名不带 schema 时用它兜底。
     */
    private static final String SCHEMA = "public";

    /**
     * 联合索引 (a, b) 按最左原则只暴露首列。
     */
    private static final String INDEX_COLUMN = "a";

    private static final Set<String> INDEXED_TABLES = Set.of("item", "order");

    private static final Connection CONNECTION = mockIndexedConnection();

    private final IllegalSQLInnerInterceptor interceptor = new IllegalSQLInnerInterceptor();

    @Override
    protected JsqlParserSupport getInterceptor() {
        return interceptor;
    }

    /**
     * 需要索引元数据的用例都传这个连接，等价于拦截器在 {@code beforePrepare} 里拿到的连接。
     */
    protected static Connection connection() {
        return CONNECTION;
    }

    private static Connection mockIndexedConnection() {
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        try {
            when(metaData.getIndexInfo(any(), any(), anyString(), eq(false), eq(true))).thenAnswer(
                    invocation -> indexInfo(
                            invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        Connection connection = mock(Connection.class);
        try {
            when(connection.getCatalog()).thenReturn(CATALOG);
            when(connection.getSchema()).thenReturn(SCHEMA);
            when(connection.getMetaData()).thenReturn(metaData);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return connection;
    }

    /**
     * 只有 {@link #CATALOG} + {@link #SCHEMA} 下的 {@link #INDEXED_TABLES} 查得到索引，其余返回空结果集。
     */
    private static ResultSet indexInfo(String catalog, String schema, String table) throws SQLException {
        boolean indexed = CATALOG.equals(catalog) && SCHEMA.equals(schema)
                && INDEXED_TABLES.contains(table.toLowerCase(Locale.ROOT));
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.next()).thenReturn(indexed, false);
        when(resultSet.getString(8)).thenReturn("1");
        when(resultSet.getString(9)).thenReturn(INDEX_COLUMN);
        return resultSet;
    }
}

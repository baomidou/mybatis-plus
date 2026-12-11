package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.test.extension.parser.JSqlParserRenderings;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 租户条件追加：INSERT 语句，含 VALUES、INSERT ... SELECT 与 ON DUPLICATE KEY UPDATE。
 *
 * @author miemie
 * @since 2020-07-30
 */
@Tag("unit")
class TenantLineInsertTest extends InnerInterceptorTestSupport {

    private final TenantLineInnerInterceptor interceptor = createInterceptor();

    TenantLineInsertTest() {
        registerInsertCases();
        registerUnionCases();
        registerDuplicateKeyCases();
    }

    @Override
    protected TenantLineInnerInterceptor getInterceptor() {
        return interceptor;
    }

    private void registerInsertCases() {
        addSql2("insert into user (id) values (?)", "INSERT INTO user (id, tenant_id) VALUES (?, 1)");

        addSql2("insert into user (id,name) values (?,?)", "INSERT INTO user (id, name, tenant_id) VALUES (?, ?, 1)");

        // batch
        addSql2("insert into user (id) values (?),(?)", "INSERT INTO user (id, tenant_id) VALUES (?, 1), (?, 1)");

        addSql2(
                "insert into user (id,name) values (?,?),(?,?)",
                "INSERT INTO user (id, name, tenant_id) VALUES (?, ?, 1), (?, ?, 1)");

        // 无 insert的列
        addSql2("insert into user value (?,?)", "INSERT INTO user VALUES (?, ?)");

        // 自己加了insert的列
        addSql2(
                "insert into user (id,name,tenant_id) value (?,?,?)",
                "INSERT INTO user (id, name, tenant_id) VALUES (?, ?, ?)");

        // insert into select
        addSql2(
                "insert into user (id,name) select id,name from item",
                "INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM item WHERE tenant_id = 1");

        addSql2(
                "insert into user (id,name) select * from item e2",
                "INSERT INTO user (id, name, tenant_id) SELECT * FROM item e2 WHERE e2.tenant_id = 1");

        addSql2("insert into user (id,name) select id,name from (select id,name from user e3) t", """
                INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM (SELECT id, name, tenant_id \
                FROM user e3 WHERE e3.tenant_id = 1) t""");

        addSql2("insert into user (id,name) select * from (select id,name from user e3) t", """
                INSERT INTO user (id, name, tenant_id) SELECT * FROM (SELECT id, name, tenant_id FROM user e3 \
                WHERE e3.tenant_id = 1) t""");

        addSql2("insert into user (id,name) select t.* from (select id,name from user e3) t", """
                INSERT INTO user (id, name, tenant_id) SELECT t.* FROM (SELECT id, name, tenant_id FROM user e3 \
                WHERE e3.tenant_id = 1) t""");

        addSql3("INSERT INTO item (id) SELECT s.val FROM item a JOIN order s ON a.tenant_id = s.tenant_id", """
                INSERT INTO item (id, tenant_id) SELECT s.val, 1 FROM item a JOIN order s ON s.tenant_id = 1 AND \
                a.tenant_id = s.tenant_id WHERE a.tenant_id = 1""", """
                INSERT INTO item (id, tenant_id) SELECT s.val, 1 FROM item a JOIN order s ON a.tenant_id = \
                s.tenant_id AND s.tenant_id = 1 WHERE a.tenant_id = 1""");

    }

    private void registerUnionCases() {
        String unionExpected = """
                INSERT INTO user (id, tenant_id) SELECT id, tenant_id FROM item WHERE tenant_id = 1 %s SELECT \
                id, tenant_id FROM user WHERE tenant_id = 1""".formatted(JSqlParserRenderings.UNION_ALL);
        addSql2("insert into user (id) select id from item union all select id from user", unionExpected);

    }

    private void registerDuplicateKeyCases() {
        addSql2("INSERT INTO user (name,age) VALUES ('秋秋',18),('秋秋','22') ON DUPLICATE KEY UPDATE age=18", """
                INSERT INTO user (name, age, tenant_id) VALUES ('秋秋', 18, 1), ('秋秋', '22', 1) ON DUPLICATE KEY \
                UPDATE age = 18, tenant_id = 1""");

    }

    private static TenantLineInnerInterceptor createInterceptor() {
        return new TenantLineInnerInterceptor(new TenantLineHandler() {

            private boolean ignoreFirst;// 需要执行 getTenantId 前必须先执行 ignoreTable

            @Override
            public Expression getTenantId() {
                assertThat(ignoreFirst).isEqualTo(true);
                ignoreFirst = false;
                return new LongValue(1);
            }

            @Override
            public boolean ignoreTable(String tableName) {
                ignoreFirst = true;
                return tableName.startsWith("cte_");
            }
        });
    }
}

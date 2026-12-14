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
        registerSubqueryCases();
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

        addSql2("INSERT INTO user (id) SELECT t.id FROM (SELECT a.id FROM item a JOIN cte_dict d ON a.id = d.id) t", """
                INSERT INTO user (id, tenant_id) SELECT t.id, tenant_id FROM (SELECT a.id, 1 AS tenant_id \
                FROM item a JOIN cte_dict d ON a.id = d.id WHERE a.tenant_id = 1) t""");

    }

    private void registerSubqueryCases() {
        addSql3("""
                WITH cte_src AS (SELECT id FROM item) INSERT INTO user (id, name) SELECT id, name FROM user \
                WHERE id IN (SELECT id FROM cte_src)""", """
                WITH cte_src AS (SELECT id FROM item WHERE tenant_id = 1) INSERT INTO user (id, name, tenant_id) \
                SELECT id, name, tenant_id FROM user WHERE tenant_id = 1 AND id IN (SELECT id FROM cte_src)""", """
                WITH cte_src AS (SELECT id FROM item WHERE tenant_id = 1) INSERT INTO user (id, name, tenant_id) \
                SELECT id, name, tenant_id FROM user WHERE id IN (SELECT id FROM cte_src) AND tenant_id = 1""");

        addSql2("INSERT INTO user (id) WITH cte_src AS (SELECT id, tenant_id FROM item) SELECT id FROM cte_src", """
                INSERT INTO user (id, tenant_id) WITH cte_src AS (SELECT id, tenant_id FROM item WHERE tenant_id = 1) \
                SELECT id, tenant_id FROM cte_src""");
        addSql2(
                "INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM item",
                "INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM item WHERE tenant_id = 1");
        addSql2("INSERT INTO user SELECT * FROM item", "INSERT INTO user SELECT * FROM item WHERE tenant_id = 1");
        addSql2(
                "INSERT INTO cte_user (id, name) SELECT id, name FROM item",
                "INSERT INTO cte_user (id, name) SELECT id, name FROM item");

        addSql3(
                """
                INSERT INTO user (id, name) SELECT id, name FROM (SELECT id, name FROM user e3) t \
                WHERE EXISTS (SELECT 1 FROM item s WHERE s.id = t.id)""",
                """
                INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM (SELECT id, name, tenant_id \
                FROM user e3 WHERE e3.tenant_id = 1) t WHERE EXISTS (SELECT 1 FROM item s WHERE s.tenant_id = 1 AND s.id = t.id)""",
                """
                INSERT INTO user (id, name, tenant_id) SELECT id, name, tenant_id FROM (SELECT id, name, tenant_id \
                FROM user e3 WHERE e3.tenant_id = 1) t WHERE EXISTS (SELECT 1 FROM item s WHERE s.id = t.id AND s.tenant_id = 1)""");

        String name = "(SELECT name FROM item WHERE id = 2)";
        String first = "(SELECT name FROM item WHERE tenant_id = 1 AND id = 2)";
        String last = "(SELECT name FROM item WHERE id = 2 AND tenant_id = 1)";
        addSql3(
                "INSERT INTO user (id, name) SELECT 1, " + name,
                "INSERT INTO user (id, name, tenant_id) SELECT 1, " + first + ", 1",
                "INSERT INTO user (id, name, tenant_id) SELECT 1, " + last + ", 1");
        addSql3(
                "INSERT INTO user (id, name) VALUES (1, " + name + ")",
                "INSERT INTO user (id, name, tenant_id) VALUES (1, " + first + ", 1)",
                "INSERT INTO user (id, name, tenant_id) VALUES (1, " + last + ", 1)");
        addSql2(
                "INSERT INTO user (id, name) VALUES (1, 'a'), (2, (SELECT name FROM item))",
                "INSERT INTO user (id, name, tenant_id) VALUES (1, 'a', 1), (2, (SELECT name FROM item WHERE tenant_id = 1), 1)");
        addSql2("INSERT INTO user (name) VALUES ((SELECT name FROM item)), ((SELECT name FROM item))", """
                INSERT INTO user (name, tenant_id) VALUES ((SELECT name FROM item WHERE tenant_id = 1), 1), \
                ((SELECT name FROM item WHERE tenant_id = 1), 1)""");
        addSql2("""
                INSERT INTO user (name, tenant_id) VALUES ((SELECT name FROM item), ?) \
                ON DUPLICATE KEY UPDATE name = (SELECT name FROM item)""", """
                INSERT INTO user (name, tenant_id) VALUES ((SELECT name FROM item WHERE tenant_id = 1), ?) \
                ON DUPLICATE KEY UPDATE name = (SELECT name FROM item WHERE tenant_id = 1)""");
    }

    private void registerUnionCases() {
        String unionExpected = """
                INSERT INTO user (id, tenant_id) SELECT id, tenant_id FROM item WHERE tenant_id = 1 %s SELECT \
                id, tenant_id FROM user WHERE tenant_id = 1""".formatted(JSqlParserRenderings.UNION_ALL);
        addSql2("insert into user (id) select id from item union all select id from user", unionExpected);

        addSql3(
                """
                INSERT INTO item (id) SELECT s.val FROM item a JOIN order s ON a.tenant_id = s.tenant_id \
                UNION ALL SELECT id FROM user""",
                """
                INSERT INTO item (id, tenant_id) SELECT s.val, 1 FROM item a JOIN order s ON s.tenant_id = 1 AND \
                a.tenant_id = s.tenant_id WHERE a.tenant_id = 1 UNION ALL SELECT id, tenant_id FROM user WHERE tenant_id = 1""",
                """
                INSERT INTO item (id, tenant_id) SELECT s.val, 1 FROM item a JOIN order s ON a.tenant_id = s.tenant_id \
                AND s.tenant_id = 1 WHERE a.tenant_id = 1 UNION ALL SELECT id, tenant_id FROM user WHERE tenant_id = 1""");

    }

    private void registerDuplicateKeyCases() {
        addSql3(
                "INSERT INTO user (id) SELECT id FROM item ON DUPLICATE KEY UPDATE id = (SELECT id FROM item WHERE id = 2)",
                """
                INSERT INTO user (id, tenant_id) SELECT id, tenant_id FROM item WHERE tenant_id = 1 \
                ON DUPLICATE KEY UPDATE id = (SELECT id FROM item WHERE tenant_id = 1 AND id = 2), tenant_id = 1""", """
                INSERT INTO user (id, tenant_id) SELECT id, tenant_id FROM item WHERE tenant_id = 1 \
                ON DUPLICATE KEY UPDATE id = (SELECT id FROM item WHERE id = 2 AND tenant_id = 1), tenant_id = 1""");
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

package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 租户条件追加：UPDATE 语句，含 SET/WHERE 子查询与 WITH。
 *
 * @author miemie
 * @since 2020-07-30
 */
@Tag("unit")
class TenantLineUpdateTest extends InnerInterceptorTestSupport {

    private final TenantLineInnerInterceptor interceptor = createInterceptor();

    TenantLineUpdateTest() {
        registerSetSubqueryCases();
        registerWhereSubqueryCases();
        registerWithCases();
        registerXorCases();
    }

    @Override
    protected TenantLineInnerInterceptor getInterceptor() {
        return interceptor;
    }

    private void registerSetSubqueryCases() {
        addSql3(
                "update user set name = ? where id = ?", "UPDATE user SET name = ? WHERE tenant_id = 1 AND id = ?",
                "UPDATE user SET name = ? WHERE id = ? AND tenant_id = 1");

        // set subSelect
        addSql3("UPDATE user e SET e.cq = (SELECT e1.total FROM user e1 WHERE e1.id = ?) WHERE e.id = ?", """
                UPDATE user e SET e.cq = (SELECT e1.total FROM user e1 WHERE e1.tenant_id = 1 AND e1.id = ?) \
                WHERE e.tenant_id = 1 AND e.id = ?""", """
                UPDATE user e SET e.cq = (SELECT e1.total FROM user e1 WHERE e1.id = ? AND e1.tenant_id = 1) \
                WHERE e.id = ? AND e.tenant_id = 1""");

        addSql2(
                "UPDATE user SET (name, age) = ('秋秋', 18), address = 'test'",
                "UPDATE user SET (name, age) = ('秋秋', 18), address = 'test' WHERE tenant_id = 1");

        addSql2(
                "UPDATE user t1 INNER JOIN user t2 ON t1.a= t2.a SET t1.b = t2.b, t1.c = t2.c",
                "UPDATE user t1 INNER JOIN user t2 ON t1.a = t2.a SET t1.b = t2.b, t1.c = t2.c WHERE t1.tenant_id = 1");

    }

    private void registerWhereSubqueryCases() {
        // WHERE 子查询同样要加租户条件
        addSql3("UPDATE user a SET balance = 77 WHERE a.id IN (SELECT s.account_id FROM item s)", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND a.id IN (SELECT s.account_id FROM \
                item s WHERE s.tenant_id = 1)""", """
                UPDATE user a SET balance = 77 WHERE a.id IN (SELECT s.account_id FROM item s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE a.id NOT IN (SELECT s.account_id FROM item s)", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND a.id NOT IN (SELECT s.account_id FROM \
                item s WHERE s.tenant_id = 1)""", """
                UPDATE user a SET balance = 77 WHERE a.id NOT IN (SELECT s.account_id FROM item s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id)", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND EXISTS (SELECT 1 FROM item s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id)""", """
                UPDATE user a SET balance = 77 WHERE EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id \
                AND s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE NOT EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id)", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND NOT EXISTS (SELECT 1 FROM item s \
                WHERE s.tenant_id = 1 AND s.account_id = a.id)""", """
                UPDATE user a SET balance = 77 WHERE NOT EXISTS (SELECT 1 FROM item s WHERE s.account_id = \
                a.id AND s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE a.id = (SELECT MIN(s.account_id) FROM item s)", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND a.id = (SELECT MIN(s.account_id) FROM \
                item s WHERE s.tenant_id = 1)""", """
                UPDATE user a SET balance = 77 WHERE a.id = (SELECT MIN(s.account_id) FROM item s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("""
                UPDATE user a SET balance = 77 WHERE CASE WHEN EXISTS (SELECT 1 FROM item s WHERE \
                s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM item \
                s WHERE s.tenant_id = 1 AND s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                UPDATE user a SET balance = 77 WHERE CASE WHEN EXISTS (SELECT 1 FROM item s WHERE \
                s.account_id = a.id AND s.tenant_id = 1) THEN 1 ELSE 0 END = 1 AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE COALESCE((SELECT MIN(s.account_id) FROM item s), 0) = a.id", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND COALESCE((SELECT MIN(s.account_id) FROM \
                item s WHERE s.tenant_id = 1), 0) = a.id""", """
                UPDATE user a SET balance = 77 WHERE COALESCE((SELECT MIN(s.account_id) FROM item s WHERE \
                s.tenant_id = 1), 0) = a.id AND a.tenant_id = 1""");

        addSql3("UPDATE user a SET balance = 77 WHERE (SELECT MIN(s.account_id) FROM item s) + 0 = a.id", """
                UPDATE user a SET balance = 77 WHERE a.tenant_id = 1 AND (SELECT MIN(s.account_id) FROM item \
                s WHERE s.tenant_id = 1) + 0 = a.id""", """
                UPDATE user a SET balance = 77 WHERE (SELECT MIN(s.account_id) FROM item s WHERE s.tenant_id \
                = 1) + 0 = a.id AND a.tenant_id = 1""");

        addSql3(
                "UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s) WHERE id = 1",
                "UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) WHERE tenant_id = 1 AND id = 1",
                "UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) WHERE id = 1 AND tenant_id = 1");

        addSql3("UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s) + 0 WHERE id = 1", """
                UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) + 0 WHERE \
                tenant_id = 1 AND id = 1""", """
                UPDATE user SET balance = (SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) + 0 WHERE \
                id = 1 AND tenant_id = 1""");

        addSql3(
                "UPDATE user SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM item s) ELSE 0 END WHERE id = 1",
                """
                UPDATE user SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM item s WHERE \
                s.tenant_id = 1) ELSE 0 END WHERE tenant_id = 1 AND id = 1""", """
                UPDATE user SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM item s WHERE \
                s.tenant_id = 1) ELSE 0 END WHERE id = 1 AND tenant_id = 1""");

        addSql3("UPDATE user SET balance = CAST((SELECT MAX(s.secret) FROM item s) AS INTEGER) WHERE id = 1", """
                UPDATE user SET balance = CAST((SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) AS \
                INTEGER) WHERE tenant_id = 1 AND id = 1""", """
                UPDATE user SET balance = CAST((SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) AS \
                INTEGER) WHERE id = 1 AND tenant_id = 1""");

        addSql3("UPDATE user SET balance = COALESCE((SELECT MAX(s.secret) FROM item s) + 0, 0) WHERE id = 1", """
                UPDATE user SET balance = COALESCE((SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) + \
                0, 0) WHERE tenant_id = 1 AND id = 1""", """
                UPDATE user SET balance = COALESCE((SELECT MAX(s.secret) FROM item s WHERE s.tenant_id = 1) + \
                0, 0) WHERE id = 1 AND tenant_id = 1""");

        addSql3(
                "UPDATE user SET balance = 77 WHERE id IN (SELECT s.account_id FROM cte_item s)",
                "UPDATE user SET balance = 77 WHERE tenant_id = 1 AND id IN (SELECT s.account_id FROM cte_item s)",
                "UPDATE user SET balance = 77 WHERE id IN (SELECT s.account_id FROM cte_item s) AND tenant_id = 1");

        addSql2(
                "UPDATE cte_user SET balance = 77 WHERE id IN (SELECT s.account_id FROM item s)",
                "UPDATE cte_user SET balance = 77 WHERE id IN (SELECT s.account_id FROM item s)");

    }

    private void registerWithCases() {
        addSql2IfSupportsDataModifyingCte(
                "WITH cte_changed AS (DELETE FROM item WHERE secret = ? RETURNING account_id) UPDATE user SET balance = ?",
                """
                WITH cte_changed AS (DELETE FROM item WHERE secret = ? RETURNING account_id) UPDATE user \
                SET balance = ? WHERE tenant_id = 1""");

    }

    private void registerXorCases() {
        addSql3(
                "UPDATE item SET status = 2 WHERE 1 XOR 0",
                "UPDATE item SET status = 2 WHERE tenant_id = 1 AND (1 XOR 0)",
                "UPDATE item SET status = 2 WHERE (1 XOR 0) AND tenant_id = 1");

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

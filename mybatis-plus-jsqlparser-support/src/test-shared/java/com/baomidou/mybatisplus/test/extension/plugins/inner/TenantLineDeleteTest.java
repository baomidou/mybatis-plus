package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 租户条件追加：DELETE 语句，含 WHERE 子查询与 WITH。
 *
 * @author miemie
 * @since 2020-07-30
 */
@Tag("unit")
class TenantLineDeleteTest extends InnerInterceptorTestSupport {

    private final TenantLineInnerInterceptor interceptor = createInterceptor();

    TenantLineDeleteTest() {
        registerWhereSubqueryCases();
        registerWithCases();
        registerXorCases();
    }

    @Override
    protected TenantLineInnerInterceptor getInterceptor() {
        return interceptor;
    }

    private void registerWhereSubqueryCases() {
        // WHERE 子查询同样要加租户条件
        addSql3(
                "DELETE FROM user a WHERE a.id IN (SELECT s.account_id FROM item s)",
                "DELETE FROM user a WHERE a.tenant_id = 1 AND a.id IN (SELECT s.account_id FROM item s WHERE s.tenant_id = 1)",
                "DELETE FROM user a WHERE a.id IN (SELECT s.account_id FROM item s WHERE s.tenant_id = 1) AND a.tenant_id = 1");

        addSql3(
                "DELETE FROM user a WHERE a.id NOT IN (SELECT s.account_id FROM item s)",
                "DELETE FROM user a WHERE a.tenant_id = 1 AND a.id NOT IN (SELECT s.account_id FROM item s WHERE s.tenant_id = 1)",
                "DELETE FROM user a WHERE a.id NOT IN (SELECT s.account_id FROM item s WHERE s.tenant_id = 1) AND a.tenant_id = 1");

        addSql3("DELETE FROM user a WHERE EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id)", """
                DELETE FROM user a WHERE a.tenant_id = 1 AND EXISTS (SELECT 1 FROM item s WHERE s.tenant_id = \
                1 AND s.account_id = a.id)""", """
                DELETE FROM user a WHERE EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3("DELETE FROM user a WHERE NOT EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id)", """
                DELETE FROM user a WHERE a.tenant_id = 1 AND NOT EXISTS (SELECT 1 FROM item s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id)""", """
                DELETE FROM user a WHERE NOT EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) AND a.tenant_id = 1""");

        addSql3(
                "DELETE FROM user a WHERE a.id = (SELECT MIN(s.account_id) FROM item s)",
                "DELETE FROM user a WHERE a.tenant_id = 1 AND a.id = (SELECT MIN(s.account_id) FROM item s WHERE s.tenant_id = 1)",
                "DELETE FROM user a WHERE a.id = (SELECT MIN(s.account_id) FROM item s WHERE s.tenant_id = 1) AND a.tenant_id = 1");

        addSql3(
                "DELETE FROM user a WHERE CASE WHEN EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id) THEN 1 ELSE 0 END = 1",
                """
                DELETE FROM user a WHERE a.tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM item s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                DELETE FROM user a WHERE CASE WHEN EXISTS (SELECT 1 FROM item s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) THEN 1 ELSE 0 END = 1 AND a.tenant_id = 1""");

        addSql3("DELETE FROM user a WHERE COALESCE((SELECT MIN(s.account_id) FROM item s), 0) = a.id", """
                DELETE FROM user a WHERE a.tenant_id = 1 AND COALESCE((SELECT MIN(s.account_id) FROM item s \
                WHERE s.tenant_id = 1), 0) = a.id""", """
                DELETE FROM user a WHERE COALESCE((SELECT MIN(s.account_id) FROM item s WHERE s.tenant_id = \
                1), 0) = a.id AND a.tenant_id = 1""");

        addSql3("DELETE FROM user a WHERE (SELECT MIN(s.account_id) FROM item s) + 0 = a.id", """
                DELETE FROM user a WHERE a.tenant_id = 1 AND (SELECT MIN(s.account_id) FROM item s WHERE \
                s.tenant_id = 1) + 0 = a.id""", """
                DELETE FROM user a WHERE (SELECT MIN(s.account_id) FROM item s WHERE s.tenant_id = 1) + 0 = \
                a.id AND a.tenant_id = 1""");

        addSql3(
                "DELETE FROM user WHERE id IN (SELECT s.account_id FROM cte_item s)",
                "DELETE FROM user WHERE tenant_id = 1 AND id IN (SELECT s.account_id FROM cte_item s)",
                "DELETE FROM user WHERE id IN (SELECT s.account_id FROM cte_item s) AND tenant_id = 1");

        addSql2(
                "DELETE FROM cte_user WHERE id IN (SELECT s.account_id FROM item s)",
                "DELETE FROM cte_user WHERE id IN (SELECT s.account_id FROM item s)");

        addSql3(
                "delete from user where id = ?", "DELETE FROM user WHERE tenant_id = 1 AND id = ?",
                "DELETE FROM user WHERE id = ? AND tenant_id = 1");

    }

    private void registerWithCases() {
        addSql2IfSupportsDataModifyingCte(
                "WITH cte_changed AS (DELETE FROM item WHERE secret = ? RETURNING account_id) DELETE FROM user", """
                WITH cte_changed AS (DELETE FROM item WHERE secret = ? RETURNING account_id) DELETE FROM \
                user WHERE tenant_id = 1""");

    }

    private void registerXorCases() {
        addSql3(
                "DELETE FROM item WHERE 1 XOR 0", "DELETE FROM item WHERE tenant_id = 1 AND (1 XOR 0)",
                "DELETE FROM item WHERE (1 XOR 0) AND tenant_id = 1");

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

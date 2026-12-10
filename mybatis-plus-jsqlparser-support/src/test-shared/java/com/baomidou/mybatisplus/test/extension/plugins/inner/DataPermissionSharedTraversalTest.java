package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.schema.Column;
import org.junit.jupiter.api.Tag;

@Tag("unit")
class DataPermissionSharedTraversalTest extends BaseMultiTableInnerInterceptorChildrenBaseTest {

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor(
            (MultiDataPermissionHandler) (table, where, mappedStatementId) -> {
                if (table.getName().startsWith("cte_")) {
                    return null;
                }
                String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
                return new EqualsTo(new Column(qualifier + ".allowed"), new LongValue(1));
            });

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return interceptor;
    }

    DataPermissionSharedTraversalTest() {
        registerSelectCases();
        registerDmlCases();
    }

    private void registerSelectCases() {
        addSql3(
                "SELECT r.id FROM records r WHERE 1 XOR 0",
                "SELECT r.id FROM records r WHERE r.allowed = 1 AND (1 XOR 0)",
                "SELECT r.id FROM records r WHERE (1 XOR 0) AND r.allowed = 1");
        addSql3("""
                WITH cte_a AS (SELECT id FROM account a WHERE a.id = ?), cte_b AS (SELECT id FROM orders \
                o WHERE o.id = ?) SELECT * FROM cte_a ca WHERE ca.id = ?""", """
                WITH cte_a AS (SELECT id FROM account a WHERE a.allowed = 1 AND a.id = ?), cte_b AS \
                (SELECT id FROM orders o WHERE o.allowed = 1 AND o.id = ?) SELECT * FROM cte_a ca WHERE ca.id \
                = ?""", """
                WITH cte_a AS (SELECT id FROM account a WHERE a.id = ? AND a.allowed = 1), cte_b AS \
                (SELECT id FROM orders o WHERE o.id = ? AND o.allowed = 1) SELECT * FROM cte_a ca WHERE ca.id \
                = ?""");
        addSql3("""
                SELECT (SELECT max(a.id) FROM account a WHERE a.id = ?), coalesce(abs((SELECT max(o.id) \
                FROM orders o WHERE o.id = ?)), 0) FROM customer c WHERE c.id = ?""", """
                SELECT (SELECT max(a.id) FROM account a WHERE a.allowed = 1 AND a.id = ?), \
                coalesce(abs((SELECT max(o.id) FROM orders o WHERE o.allowed = 1 AND o.id = ?)), 0) FROM \
                customer c WHERE c.allowed = 1 AND c.id = ?""", """
                SELECT (SELECT max(a.id) FROM account a WHERE a.id = ? AND a.allowed = 1), \
                coalesce(abs((SELECT max(o.id) FROM orders o WHERE o.id = ? AND o.allowed = 1)), 0) FROM \
                customer c WHERE c.id = ? AND c.allowed = 1""");
        addSql3("SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.product_id = p.id WHERE s.id = ?", """
                SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.allowed = 1 AND \
                t.product_id = p.id WHERE s.allowed = 1 AND p.allowed = 1 AND s.id = ?""", """
                SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.product_id = p.id AND \
                t.allowed = 1 WHERE s.id = ? AND s.allowed = 1 AND p.allowed = 1""");
    }

    private void registerDmlCases() {
        addSql3("UPDATE account a SET balance = (SELECT MAX(o.amount) FROM orders o WHERE o.id = ?) WHERE a.id = ?", """
                UPDATE account a SET balance = (SELECT MAX(o.amount) FROM orders o WHERE o.allowed = 1 AND \
                o.id = ?) WHERE a.allowed = 1 AND a.id = ?""", """
                UPDATE account a SET balance = (SELECT MAX(o.amount) FROM orders o WHERE o.id = ? AND \
                o.allowed = 1) WHERE a.id = ? AND a.allowed = 1""");
        addSql3("""
                UPDATE account a SET balance = COALESCE((SELECT MAX(o.amount) FROM orders o), 0), quota = \
                (SELECT MAX(c.quota) FROM customer c) WHERE a.id = ?""", """
                UPDATE account a SET balance = COALESCE((SELECT MAX(o.amount) FROM orders o WHERE o.allowed = \
                1), 0), quota = (SELECT MAX(c.quota) FROM customer c WHERE c.allowed = 1) WHERE a.allowed = 1 \
                AND a.id = ?""", """
                UPDATE account a SET balance = COALESCE((SELECT MAX(o.amount) FROM orders o WHERE o.allowed = \
                1), 0), quota = (SELECT MAX(c.quota) FROM customer c WHERE c.allowed = 1) WHERE a.id = ? AND \
                a.allowed = 1""");
        addSql3("UPDATE account a SET balance = ? WHERE a.id IN (SELECT o.account_id FROM orders o WHERE o.id = ?)", """
                UPDATE account a SET balance = ? WHERE a.allowed = 1 AND a.id IN (SELECT o.account_id \
                FROM orders o WHERE o.allowed = 1 AND o.id = ?)""", """
                UPDATE account a SET balance = ? WHERE a.id IN (SELECT o.account_id FROM orders o WHERE \
                o.id = ? AND o.allowed = 1) AND a.allowed = 1""");
        addSql3("DELETE FROM account a WHERE EXISTS (SELECT 1 FROM orders o WHERE o.account_id = a.id)", """
                DELETE FROM account a WHERE a.allowed = 1 AND EXISTS (SELECT 1 FROM orders o WHERE o.allowed = \
                1 AND o.account_id = a.id)""", """
                DELETE FROM account a WHERE EXISTS (SELECT 1 FROM orders o WHERE o.account_id = a.id AND \
                o.allowed = 1) AND a.allowed = 1""");
        addSql3("""
                DELETE FROM account a WHERE CASE WHEN EXISTS (SELECT 1 FROM orders o WHERE o.account_id = \
                a.id) THEN 1 ELSE 0 END = 1""", """
                DELETE FROM account a WHERE a.allowed = 1 AND CASE WHEN EXISTS (SELECT 1 FROM orders o WHERE \
                o.allowed = 1 AND o.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                DELETE FROM account a WHERE CASE WHEN EXISTS (SELECT 1 FROM orders o WHERE o.account_id = a.id \
                AND o.allowed = 1) THEN 1 ELSE 0 END = 1 AND a.allowed = 1""");
        addSql3(
                "UPDATE cte_account a SET balance = (SELECT MAX(o.amount) FROM orders o) WHERE a.id = ?",
                "UPDATE cte_account a SET balance = (SELECT MAX(o.amount) FROM orders o WHERE o.allowed = 1) WHERE a.id = ?",
                "UPDATE cte_account a SET balance = (SELECT MAX(o.amount) FROM orders o WHERE o.allowed = 1) WHERE a.id = ?");
        addSql3(
                "DELETE FROM account a WHERE a.id IN (SELECT o.account_id FROM cte_orders o)",
                "DELETE FROM account a WHERE a.allowed = 1 AND a.id IN (SELECT o.account_id FROM cte_orders o)",
                "DELETE FROM account a WHERE a.id IN (SELECT o.account_id FROM cte_orders o) AND a.allowed = 1");
        addSql3("""
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.total > ?) UPDATE account AS a SET \
                balance = ? WHERE a.id IN (SELECT co.id FROM cte_orders co) AND a.id = ?""", """
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.allowed = 1 AND o.total > ?) UPDATE \
                account AS a SET balance = ? WHERE a.allowed = 1 AND a.id IN (SELECT co.id FROM cte_orders co) \
                AND a.id = ?""", """
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.total > ? AND o.allowed = 1) UPDATE \
                account AS a SET balance = ? WHERE a.id IN (SELECT co.id FROM cte_orders co) AND a.id = ? \
                AND a.allowed = 1""");
        addSql3("""
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.total > ?) DELETE FROM account AS a \
                WHERE a.id IN (SELECT co.id FROM cte_orders co) AND a.id = ?""", """
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.allowed = 1 AND o.total > ?) DELETE \
                FROM account AS a WHERE a.allowed = 1 AND a.id IN (SELECT co.id FROM cte_orders co) AND a.id = ?""", """
                WITH cte_orders AS (SELECT id FROM orders o WHERE o.total > ? AND o.allowed = 1) DELETE \
                FROM account AS a WHERE a.id IN (SELECT co.id FROM cte_orders co) AND a.id = ? AND a.allowed = 1""");
    }
}

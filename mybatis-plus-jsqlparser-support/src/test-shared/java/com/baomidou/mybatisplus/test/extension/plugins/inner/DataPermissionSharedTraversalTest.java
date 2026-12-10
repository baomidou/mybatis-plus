package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.schema.Column;
import org.junit.jupiter.api.Tag;

@Tag("unit")
class DataPermissionSharedTraversalTest extends BaseMultiTableInnerInterceptorChildrenBaseTest {

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor(
            (table, where, mappedStatementId) -> {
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
        registerProjectionSubqueryCases();
        registerPredicateSubqueryCases();
        registerJoinCases();
        registerWithCases();
        registerDmlCases();
    }

    private void registerSelectCases() {
        addSql3(
                "SELECT r.id FROM records r WHERE 1 XOR 0",
                "SELECT r.id FROM records r WHERE r.allowed = 1 AND (1 XOR 0)",
                "SELECT r.id FROM records r WHERE (1 XOR 0) AND r.allowed = 1");
        addSql3("""
                SELECT (SELECT max(a.id) FROM account a WHERE a.id = ?), coalesce(abs((SELECT max(o.id) \
                FROM orders o WHERE o.id = ?)), 0) FROM customer c WHERE c.id = ?""", """
                SELECT (SELECT max(a.id) FROM account a WHERE a.allowed = 1 AND a.id = ?), \
                coalesce(abs((SELECT max(o.id) FROM orders o WHERE o.allowed = 1 AND o.id = ?)), 0) FROM \
                customer c WHERE c.allowed = 1 AND c.id = ?""", """
                SELECT (SELECT max(a.id) FROM account a WHERE a.id = ? AND a.allowed = 1), \
                coalesce(abs((SELECT max(o.id) FROM orders o WHERE o.id = ? AND o.allowed = 1)), 0) FROM \
                customer c WHERE c.id = ? AND c.allowed = 1""");
        addSql3("SELECT id FROM items GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE items.allowed = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE \
                rules.allowed = 1 AND val > 0)""", """
                SELECT id FROM items WHERE items.allowed = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE \
                val > 0 AND rules.allowed = 1)""");
        addSql2("SELECT id FROM items ORDER BY ABS(id - (SELECT val FROM rules))", """
                SELECT id FROM items WHERE items.allowed = 1 ORDER BY ABS(id - (SELECT val FROM rules WHERE \
                rules.allowed = 1))""");
    }

    private void registerProjectionSubqueryCases() {
        addSql3(
                "SELECT (SELECT val FROM rules) FROM items WHERE id = 1",
                "SELECT (SELECT val FROM rules WHERE rules.allowed = 1) FROM items WHERE items.allowed = 1 AND id = 1",
                "SELECT (SELECT val FROM rules WHERE rules.allowed = 1) FROM items WHERE id = 1 AND items.allowed = 1");
        addSql3("SELECT (SELECT val FROM rules) + 0 FROM items WHERE id = 1", """
                SELECT (SELECT val FROM rules WHERE rules.allowed = 1) + 0 FROM items WHERE items.allowed = 1 AND \
                id = 1""", """
                SELECT (SELECT val FROM rules WHERE rules.allowed = 1) + 0 FROM items WHERE id = 1 AND \
                items.allowed = 1""");
        addSql3("SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules) ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE rules.allowed = 1) ELSE 0 END FROM items \
                WHERE items.allowed = 1 AND id = 1""", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE rules.allowed = 1) ELSE 0 END FROM items \
                WHERE id = 1 AND items.allowed = 1""");
        addSql3("SELECT CASE WHEN (SELECT val FROM rules) > 0 THEN 1 ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN (SELECT val FROM rules WHERE rules.allowed = 1) > 0 THEN 1 ELSE 0 END FROM items \
                WHERE items.allowed = 1 AND id = 1""", """
                SELECT CASE WHEN (SELECT val FROM rules WHERE rules.allowed = 1) > 0 THEN 1 ELSE 0 END FROM items \
                WHERE id = 1 AND items.allowed = 1""");
        addSql3("SELECT CAST((SELECT val FROM rules) AS INTEGER) FROM items WHERE id = 1", """
                SELECT CAST((SELECT val FROM rules WHERE rules.allowed = 1) AS INTEGER) FROM items WHERE \
                items.allowed = 1 AND id = 1""", """
                SELECT CAST((SELECT val FROM rules WHERE rules.allowed = 1) AS INTEGER) FROM items WHERE id = 1 \
                AND items.allowed = 1""");
        addSql3("SELECT COALESCE((SELECT val FROM rules) + 0, 0) FROM items WHERE id = 1", """
                SELECT COALESCE((SELECT val FROM rules WHERE rules.allowed = 1) + 0, 0) FROM items WHERE \
                items.allowed = 1 AND id = 1""", """
                SELECT COALESCE((SELECT val FROM rules WHERE rules.allowed = 1) + 0, 0) FROM items WHERE id = 1 \
                AND items.allowed = 1""");
        addSql3("SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules) ELSE 0 END) FROM items WHERE id = 1", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE rules.allowed = 1) ELSE 0 END) FROM \
                items WHERE items.allowed = 1 AND id = 1""", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE rules.allowed = 1) ELSE 0 END) FROM \
                items WHERE id = 1 AND items.allowed = 1""");
        addSql3("SELECT -(-(SELECT val FROM rules)) FROM items WHERE id = 1", """
                SELECT -(-(SELECT val FROM rules WHERE rules.allowed = 1)) FROM items WHERE items.allowed = 1 AND \
                id = 1""", """
                SELECT -(-(SELECT val FROM rules WHERE rules.allowed = 1)) FROM items WHERE id = 1 AND \
                items.allowed = 1""");
        addSql3("SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0) THEN 1 ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE rules.allowed = 1 AND val > 0) THEN 1 ELSE 0 \
                END FROM items WHERE items.allowed = 1 AND id = 1""", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0 AND rules.allowed = 1) THEN 1 ELSE 0 \
                END FROM items WHERE id = 1 AND items.allowed = 1""");
    }

    private void registerPredicateSubqueryCases() {
        addSql3("SELECT id FROM items WHERE COALESCE((SELECT val FROM rules), 0) > 0", """
                SELECT id FROM items WHERE items.allowed = 1 AND COALESCE((SELECT val FROM rules WHERE \
                rules.allowed = 1), 0) > 0""", """
                SELECT id FROM items WHERE COALESCE((SELECT val FROM rules WHERE rules.allowed = 1), 0) > 0 AND \
                items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE CAST((SELECT val FROM rules) AS INTEGER) > 0", """
                SELECT id FROM items WHERE items.allowed = 1 AND CAST((SELECT val FROM rules WHERE rules.allowed = \
                1) AS INTEGER) > 0""", """
                SELECT id FROM items WHERE CAST((SELECT val FROM rules WHERE rules.allowed = 1) AS INTEGER) > 0 \
                AND items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE CASE WHEN (SELECT val FROM rules) > 0 THEN 1 ELSE 0 END = 1", """
                SELECT id FROM items WHERE items.allowed = 1 AND CASE WHEN (SELECT val FROM rules WHERE \
                rules.allowed = 1) > 0 THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM items WHERE CASE WHEN (SELECT val FROM rules WHERE rules.allowed = 1) > 0 THEN 1 \
                ELSE 0 END = 1 AND items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE (SELECT val FROM rules) BETWEEN 1 AND 2", """
                SELECT id FROM items WHERE items.allowed = 1 AND (SELECT val FROM rules WHERE rules.allowed = 1) \
                BETWEEN 1 AND 2""", """
                SELECT id FROM items WHERE (SELECT val FROM rules WHERE rules.allowed = 1) BETWEEN 1 AND 2 AND \
                items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE 1 BETWEEN 0 AND (SELECT val FROM rules)", """
                SELECT id FROM items WHERE items.allowed = 1 AND 1 BETWEEN 0 AND (SELECT val FROM rules WHERE \
                rules.allowed = 1)""", """
                SELECT id FROM items WHERE 1 BETWEEN 0 AND (SELECT val FROM rules WHERE rules.allowed = 1) AND \
                items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE (SELECT val FROM rules) IN (1, 2)", """
                SELECT id FROM items WHERE items.allowed = 1 AND (SELECT val FROM rules WHERE rules.allowed = 1) \
                IN (1, 2)""", """
                SELECT id FROM items WHERE (SELECT val FROM rules WHERE rules.allowed = 1) IN (1, 2) AND \
                items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE 1 IN ((SELECT val FROM rules), 2)", """
                SELECT id FROM items WHERE items.allowed = 1 AND 1 IN ((SELECT val FROM rules WHERE rules.allowed \
                = 1), 2)""", """
                SELECT id FROM items WHERE 1 IN ((SELECT val FROM rules WHERE rules.allowed = 1), 2) AND \
                items.allowed = 1""");
        addSql3(
                "SELECT id FROM items WHERE (SELECT val FROM rules) > 0",
                "SELECT id FROM items WHERE items.allowed = 1 AND (SELECT val FROM rules WHERE rules.allowed = 1) > 0",
                "SELECT id FROM items WHERE (SELECT val FROM rules WHERE rules.allowed = 1) > 0 AND items.allowed = 1");
        addSql3("SELECT id FROM items WHERE (SELECT val FROM rules WHERE val > 0) IS NOT NULL", """
                SELECT id FROM items WHERE items.allowed = 1 AND (SELECT val FROM rules WHERE rules.allowed = 1 \
                AND val > 0) IS NOT NULL""", """
                SELECT id FROM items WHERE (SELECT val FROM rules WHERE val > 0 AND rules.allowed = 1) IS NOT NULL \
                AND items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE id IN (SELECT tenant_id FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE items.allowed = 1 AND id IN (SELECT tenant_id FROM rules WHERE \
                rules.allowed = 1 AND val > 0)""", """
                SELECT id FROM items WHERE id IN (SELECT tenant_id FROM rules WHERE val > 0 AND rules.allowed = 1) \
                AND items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0) THEN 1 ELSE 0 END = 1", """
                SELECT id FROM items WHERE items.allowed = 1 AND CASE WHEN EXISTS (SELECT 1 FROM rules WHERE \
                rules.allowed = 1 AND val > 0) THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM items WHERE CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0 AND rules.allowed = \
                1) THEN 1 ELSE 0 END = 1 AND items.allowed = 1""");
        addSql3("SELECT id FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE items.allowed = 1 AND EXISTS (SELECT 1 FROM rules WHERE rules.allowed = \
                1 AND val > 0)""", """
                SELECT id FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0 AND rules.allowed = 1) AND \
                items.allowed = 1""");
        addSql3("""
                SELECT a.id FROM items a WHERE COALESCE((SELECT s.val FROM rules s WHERE s.id = :first), 0) > \
                :second AND EXISTS (SELECT 1 FROM cte_rules p WHERE p.id = a.id)""", """
                SELECT a.id FROM items a WHERE a.allowed = 1 AND COALESCE((SELECT s.val FROM rules s WHERE \
                s.allowed = 1 AND s.id = :first), 0) > :second AND EXISTS (SELECT 1 FROM cte_rules p WHERE p.id = \
                a.id)""", """
                SELECT a.id FROM items a WHERE COALESCE((SELECT s.val FROM rules s WHERE s.id = :first AND \
                s.allowed = 1), 0) > :second AND EXISTS (SELECT 1 FROM cte_rules p WHERE p.id = a.id) AND \
                a.allowed = 1""");
    }

    private void registerJoinCases() {
        addSql3("SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.product_id = p.id WHERE s.id = ?", """
                SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.allowed = 1 AND \
                t.product_id = p.id WHERE s.allowed = 1 AND p.allowed = 1 AND s.id = ?""", """
                SELECT p.id FROM store s CROSS JOIN product p LEFT JOIN stock t ON t.product_id = p.id AND \
                t.allowed = 1 WHERE s.id = ? AND s.allowed = 1 AND p.allowed = 1""");
        addSql3("SELECT a.id FROM items a LEFT JOIN rules s ON s.val = (SELECT val FROM rules)", """
                SELECT a.id FROM items a LEFT JOIN rules s ON s.allowed = 1 AND s.val = (SELECT val FROM rules \
                WHERE rules.allowed = 1) WHERE a.allowed = 1""", """
                SELECT a.id FROM items a LEFT JOIN rules s ON s.val = (SELECT val FROM rules WHERE rules.allowed = \
                1) AND s.allowed = 1 WHERE a.allowed = 1""");
    }

    private void registerWithCases() {
        addSql3("""
                WITH cte_a AS (SELECT id FROM account a WHERE a.id = ?), cte_b AS (SELECT id FROM orders \
                o WHERE o.id = ?) SELECT * FROM cte_a ca WHERE ca.id = ?""", """
                WITH cte_a AS (SELECT id FROM account a WHERE a.allowed = 1 AND a.id = ?), cte_b AS \
                (SELECT id FROM orders o WHERE o.allowed = 1 AND o.id = ?) SELECT * FROM cte_a ca WHERE ca.id \
                = ?""", """
                WITH cte_a AS (SELECT id FROM account a WHERE a.id = ? AND a.allowed = 1), cte_b AS \
                (SELECT id FROM orders o WHERE o.id = ? AND o.allowed = 1) SELECT * FROM cte_a ca WHERE ca.id \
                = ?""");
        addSql2("SELECT id FROM (WITH q AS (SELECT id, allowed FROM items s) SELECT id FROM q) t", """
                SELECT id FROM (WITH q AS (SELECT id, allowed FROM items s WHERE s.allowed = 1) SELECT id FROM q \
                WHERE q.allowed = 1) t""");
        addSql3("SELECT id FROM items WHERE id IN (WITH q AS (SELECT id, allowed FROM items s) SELECT id FROM q)", """
                SELECT id FROM items WHERE items.allowed = 1 AND id IN (WITH q AS (SELECT id, allowed FROM items s \
                WHERE s.allowed = 1) SELECT id FROM q WHERE q.allowed = 1)""", """
                SELECT id FROM items WHERE id IN (WITH q AS (SELECT id, allowed FROM items s WHERE s.allowed = 1) \
                SELECT id FROM q WHERE q.allowed = 1) AND items.allowed = 1""");
        addSql2("(WITH q AS (SELECT id, allowed FROM items s) SELECT id FROM q)", """
                (WITH q AS (SELECT id, allowed FROM items s WHERE s.allowed = 1) SELECT id FROM q WHERE q.allowed \
                = 1)""");
        addSql2("WITH r AS (WITH q AS (SELECT id, allowed FROM items s) SELECT * FROM q) SELECT id FROM r", """
                WITH r AS (WITH q AS (SELECT id, allowed FROM items s WHERE s.allowed = 1) SELECT * FROM q WHERE \
                q.allowed = 1) SELECT id FROM r WHERE r.allowed = 1""");
        addSql2("(WITH q AS (SELECT id, allowed FROM items s) SELECT id FROM q UNION SELECT 1)", """
                (WITH q AS (SELECT id, allowed FROM items s WHERE s.allowed = 1) SELECT id FROM q WHERE q.allowed \
                = 1 UNION SELECT 1)""");
        addSql3IfSupportsDataModifyingCte("""
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.id > ?""", """
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.allowed = 1 AND c.id > ?""", """
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.id > ? AND c.allowed = 1""");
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
        addSql3("UPDATE items SET balance = COALESCE((SELECT val FROM rules), 0) WHERE id = 1", """
                UPDATE items SET balance = COALESCE((SELECT val FROM rules WHERE rules.allowed = 1), 0) WHERE \
                items.allowed = 1 AND id = 1""", """
                UPDATE items SET balance = COALESCE((SELECT val FROM rules WHERE rules.allowed = 1), 0) WHERE id = \
                1 AND items.allowed = 1""");
        addSql3("DELETE FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0)", """
                DELETE FROM items WHERE items.allowed = 1 AND EXISTS (SELECT 1 FROM rules WHERE rules.allowed = 1 \
                AND val > 0)""", """
                DELETE FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0 AND rules.allowed = 1) AND \
                items.allowed = 1""");
    }

}

package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;

/**
 * 数据权限 SELECT 用例：子查询、CTE、括号与 UNION 的改写。
 * <p>
 * 条件统一取 {@code <别名>.allowed = 1}，{@code cte_} 前缀表视为已受控不追加。
 *
 * @author hubin
 * @author nieqiurong
 * @since 3.4.1
 */
@Tag("unit")
class DataPermissionSelectTest extends InnerInterceptorTestSupport {

    private static final String SKIP_ROLE_FILTER = "example.UserMapper.selectWithoutRoleFilter";

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor(
            (table, where, mappedStatementId) -> {
                if (table.getName().startsWith("cte_")
                        || (SKIP_ROLE_FILTER.equals(mappedStatementId) && "role".equals(table.getName()))) {
                    return null;
                }
                String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
                return new EqualsTo(new Column(qualifier + ".allowed"), new LongValue(1));
            });

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return interceptor;
    }

    DataPermissionSelectTest() {
        registerSelectCases();
        registerProjectionSubqueryCases();
        registerPredicateSubqueryCases();
        registerWithCases();
        registerParenthesizedCases();
    }

    private void registerSelectCases() {
        addSql2(
                "SELECT * FROM user a NATURAL JOIN orders b",
                "SELECT * FROM user a NATURAL JOIN orders b WHERE a.allowed = 1 AND b.allowed = 1");
        addSql2(
                "SELECT * FROM user a NATURAL INNER JOIN orders b",
                "SELECT * FROM user a INNER JOIN orders b WHERE a.allowed = 1 AND b.allowed = 1");
        addSql2(
                "SELECT * FROM user a INNER JOIN orders b",
                "SELECT * FROM user a INNER JOIN orders b WHERE a.allowed = 1 AND b.allowed = 1");
        addSql2(
                "SELECT * FROM user a JOIN orders b",
                "SELECT * FROM user a JOIN orders b WHERE a.allowed = 1 AND b.allowed = 1");
        addSql2("SELECT * FROM user a JOIN orders b INNER JOIN item c", """
                SELECT * FROM user a JOIN orders b INNER JOIN item c WHERE a.allowed = 1 AND b.allowed = 1 \
                AND c.allowed = 1""");

        addSql2(
                "SELECT (SELECT MAX(id) FROM role) FROM user",
                "SELECT (SELECT MAX(id) FROM role) FROM user WHERE user.allowed = 1", SKIP_ROLE_FILTER);
        addSql2(
                "SELECT TRIM(LEADING FROM name) FROM user",
                "SELECT Trim( LEADING FROM name ) FROM user WHERE user.allowed = 1");
        addSql3(
                "SELECT id FROM item WHERE id = 1", "SELECT id FROM item WHERE item.allowed = 1 AND id = 1",
                "SELECT id FROM item WHERE id = 1 AND item.allowed = 1");
        addSql3("SELECT (SELECT max(o.id) FROM order o WHERE o.id = 1) FROM user u WHERE u.id = 2", """
                SELECT (SELECT max(o.id) FROM order o WHERE o.allowed = 1 AND o.id = 1) FROM user u WHERE \
                u.allowed = 1 AND u.id = 2""", """
                SELECT (SELECT max(o.id) FROM order o WHERE o.id = 1 AND o.allowed = 1) FROM user u WHERE \
                u.id = 2 AND u.allowed = 1""");
        addSql3("SELECT id FROM item GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE order.val = 1)", """
                SELECT id FROM item WHERE item.allowed = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE \
                order.allowed = 1 AND order.val = 1)""", """
                SELECT id FROM item WHERE item.allowed = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE \
                order.val = 1 AND order.allowed = 1)""");
        addSql2("SELECT id FROM item ORDER BY ABS(id - (SELECT val FROM order))", """
                SELECT id FROM item WHERE item.allowed = 1 ORDER BY ABS(id - (SELECT val FROM order WHERE \
                order.allowed = 1))""");
    }

    private void registerProjectionSubqueryCases() {
        addSql2("SELECT ARRAY_AGG(id ORDER BY (SELECT id FROM role)) OVER (PARTITION BY dept_id) FROM user", """
                SELECT ARRAY_AGG(id ORDER BY (SELECT id FROM role WHERE role.allowed = 1)) \
                OVER (PARTITION BY dept_id ) FROM user WHERE user.allowed = 1""");
        addSql2("""
                SELECT SUM(id) FILTER (WHERE EXISTS (SELECT 1 FROM role)) OVER (PARTITION BY (SELECT id FROM dept) \
                ORDER BY (SELECT id FROM item)) FROM user""", """
                SELECT SUM(id) FILTER (WHERE EXISTS (SELECT 1 FROM role WHERE role.allowed = 1)) \
                OVER (PARTITION BY (SELECT id FROM dept WHERE dept.allowed = 1) \
                ORDER BY (SELECT id FROM item WHERE item.allowed = 1)) FROM user WHERE user.allowed = 1""");
        addSql2("SELECT PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY (SELECT id FROM role)) FROM user", """
                SELECT PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY (SELECT id FROM role WHERE role.allowed = 1)) \
                FROM user WHERE user.allowed = 1""");
        addSql2("SELECT LAG((SELECT n FROM a), (SELECT n FROM b), (SELECT n FROM c)) OVER (ORDER BY id) FROM user", """
                SELECT LAG((SELECT n FROM a WHERE a.allowed = 1), (SELECT n FROM b WHERE b.allowed = 1), \
                (SELECT n FROM c WHERE c.allowed = 1)) OVER (ORDER BY id) FROM user WHERE user.allowed = 1""");
        addSql2("SELECT SUM(id) OVER (ORDER BY id ROWS (SELECT n FROM item) PRECEDING) FROM user", """
                SELECT SUM(id) OVER (ORDER BY id ROWS (SELECT n FROM item WHERE item.allowed = 1) PRECEDING) \
                FROM user WHERE user.allowed = 1""");
        addSql2("SELECT TRIM(BOTH '0' FROM (SELECT MAX(name) FROM role)) FROM user", """
                SELECT Trim( BOTH '0' FROM (SELECT MAX(name) FROM role WHERE role.allowed = 1) ) FROM user \
                WHERE user.allowed = 1""");
        addSql2("SELECT CONVERT((SELECT MAX(name) FROM role) USING utf8) FROM user", """
                SELECT CONVERT( (SELECT MAX(name) FROM role WHERE role.allowed = 1) USING utf8 ) FROM user \
                WHERE user.allowed = 1""");
        addSql3("SELECT (SELECT val FROM order) + 0 FROM item WHERE id = 1", """
                SELECT (SELECT val FROM order WHERE order.allowed = 1) + 0 FROM item WHERE item.allowed = 1 \
                AND id = 1""", """
                SELECT (SELECT val FROM order WHERE order.allowed = 1) + 0 FROM item WHERE id = 1 AND \
                item.allowed = 1""");
        addSql3("SELECT CASE WHEN id = 1 THEN (SELECT val FROM order) ELSE 0 END FROM item WHERE id = 1", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM order WHERE order.allowed = 1) ELSE 0 END FROM item \
                WHERE item.allowed = 1 AND id = 1""", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM order WHERE order.allowed = 1) ELSE 0 END FROM item \
                WHERE id = 1 AND item.allowed = 1""");
        addSql3("SELECT CAST((SELECT val FROM order) AS INTEGER) FROM item WHERE id = 1", """
                SELECT CAST((SELECT val FROM order WHERE order.allowed = 1) AS INTEGER) FROM item WHERE \
                item.allowed = 1 AND id = 1""", """
                SELECT CAST((SELECT val FROM order WHERE order.allowed = 1) AS INTEGER) FROM item WHERE id = 1 \
                AND item.allowed = 1""");
        addSql3("SELECT COALESCE((SELECT val FROM order) + 0, 0) FROM item WHERE id = 1", """
                SELECT COALESCE((SELECT val FROM order WHERE order.allowed = 1) + 0, 0) FROM item WHERE \
                item.allowed = 1 AND id = 1""", """
                SELECT COALESCE((SELECT val FROM order WHERE order.allowed = 1) + 0, 0) FROM item WHERE id = 1 \
                AND item.allowed = 1""");
        addSql3(
                "SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE order.val = 1) THEN 1 ELSE 0 END FROM item WHERE id = 1",
                """
                        SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE order.allowed = 1 AND order.val = 1) \
                        THEN 1 ELSE 0 END FROM item WHERE item.allowed = 1 AND id = 1""", """
                        SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE order.val = 1 AND order.allowed = 1) \
                        THEN 1 ELSE 0 END FROM item WHERE id = 1 AND item.allowed = 1""");
    }

    private void registerPredicateSubqueryCases() {
        for (String comparison : new String[]{"= ANY", "> ALL", "< SOME"}) {
            String predicate = "id " + comparison + "(SELECT user_id FROM role WHERE role.allowed = 1)";
            addSql3(
                    "SELECT id FROM user WHERE id " + comparison + " (SELECT user_id FROM role)",
                    "SELECT id FROM user WHERE user.allowed = 1 AND " + predicate,
                    "SELECT id FROM user WHERE " + predicate + " AND user.allowed = 1");
        }
        addSql3("SELECT id FROM item WHERE COALESCE((SELECT val FROM order), 0) = 1", """
                SELECT id FROM item WHERE item.allowed = 1 AND COALESCE((SELECT val FROM order WHERE \
                order.allowed = 1), 0) = 1""", """
                SELECT id FROM item WHERE COALESCE((SELECT val FROM order WHERE order.allowed = 1), 0) = 1 AND \
                item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE CAST((SELECT val FROM order) AS INTEGER) = 1", """
                SELECT id FROM item WHERE item.allowed = 1 AND CAST((SELECT val FROM order WHERE order.allowed = \
                1) AS INTEGER) = 1""", """
                SELECT id FROM item WHERE CAST((SELECT val FROM order WHERE order.allowed = 1) AS INTEGER) = 1 \
                AND item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE (SELECT val FROM order) BETWEEN 1 AND 2", """
                SELECT id FROM item WHERE item.allowed = 1 AND (SELECT val FROM order WHERE order.allowed = 1) \
                BETWEEN 1 AND 2""", """
                SELECT id FROM item WHERE (SELECT val FROM order WHERE order.allowed = 1) BETWEEN 1 AND 2 AND \
                item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE (SELECT val FROM order) IN (1, 2)", """
                SELECT id FROM item WHERE item.allowed = 1 AND (SELECT val FROM order WHERE order.allowed = 1) \
                IN (1, 2)""", """
                SELECT id FROM item WHERE (SELECT val FROM order WHERE order.allowed = 1) IN (1, 2) AND \
                item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE id IN (SELECT user_id FROM order WHERE order.val = 1)", """
                SELECT id FROM item WHERE item.allowed = 1 AND id IN (SELECT user_id FROM order WHERE \
                order.allowed = 1 AND order.val = 1)""", """
                SELECT id FROM item WHERE id IN (SELECT user_id FROM order WHERE order.val = 1 AND order.allowed = 1) \
                AND item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE EXISTS (SELECT 1 FROM order WHERE order.val = 1)", """
                SELECT id FROM item WHERE item.allowed = 1 AND EXISTS (SELECT 1 FROM order WHERE order.allowed = \
                1 AND order.val = 1)""", """
                SELECT id FROM item WHERE EXISTS (SELECT 1 FROM order WHERE order.val = 1 AND order.allowed = 1) AND \
                item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE (SELECT val FROM order) IS NOT NULL", """
                SELECT id FROM item WHERE item.allowed = 1 AND (SELECT val FROM order WHERE order.allowed = 1) \
                IS NOT NULL""", """
                SELECT id FROM item WHERE (SELECT val FROM order WHERE order.allowed = 1) IS NOT NULL AND \
                item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE (SELECT val FROM order) = 1", """
                SELECT id FROM item WHERE item.allowed = 1 AND (SELECT val FROM order WHERE order.allowed = 1) = 1""", """
                        SELECT id FROM item WHERE (SELECT val FROM order WHERE order.allowed = 1) = 1 AND \
                        item.allowed = 1""");
        addSql3("SELECT id FROM item WHERE CASE WHEN (SELECT val FROM order) = 1 THEN 1 ELSE 0 END = 1", """
                SELECT id FROM item WHERE item.allowed = 1 AND CASE WHEN (SELECT val FROM order WHERE \
                order.allowed = 1) = 1 THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM item WHERE CASE WHEN (SELECT val FROM order WHERE order.allowed = 1) = 1 THEN 1 \
                ELSE 0 END = 1 AND item.allowed = 1""");
        // cte_ 前缀表视作已受控，只改写 item
        addSql3("SELECT i.id FROM item i WHERE EXISTS (SELECT 1 FROM cte_order p WHERE p.id = i.id)", """
                SELECT i.id FROM item i WHERE i.allowed = 1 AND EXISTS (SELECT 1 FROM cte_order p WHERE \
                p.id = i.id)""", """
                SELECT i.id FROM item i WHERE EXISTS (SELECT 1 FROM cte_order p WHERE p.id = i.id) AND \
                i.allowed = 1""");
    }

    private void registerWithCases() {
        addSql3("WITH cte_a AS (SELECT id FROM user u WHERE u.id = 1) SELECT * FROM cte_a ca WHERE ca.id = 2", """
                WITH cte_a AS (SELECT id FROM user u WHERE u.allowed = 1 AND u.id = 1) SELECT * FROM \
                cte_a ca WHERE ca.id = 2""", """
                WITH cte_a AS (SELECT id FROM user u WHERE u.id = 1 AND u.allowed = 1) SELECT * FROM \
                cte_a ca WHERE ca.id = 2""");
        addSql2("SELECT id FROM (WITH q AS (SELECT id, allowed FROM item i) SELECT id FROM q) t", """
                SELECT id FROM (WITH q AS (SELECT id, allowed FROM item i WHERE i.allowed = 1) SELECT id FROM q \
                WHERE q.allowed = 1) t""");
        addSql2("WITH t2 AS (WITH q AS (SELECT id, allowed FROM item i) SELECT * FROM q) SELECT id FROM t2", """
                WITH t2 AS (WITH q AS (SELECT id, allowed FROM item i WHERE i.allowed = 1) SELECT * FROM q \
                WHERE q.allowed = 1) SELECT id FROM t2 WHERE t2.allowed = 1""");
        addSql3IfSupportsDataModifyingCte("""
                WITH changed AS (DELETE FROM item WHERE id = 1 RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.id = 2""", """
                WITH changed AS (DELETE FROM item WHERE id = 1 RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.allowed = 1 AND c.id = 2""", """
                WITH changed AS (DELETE FROM item WHERE id = 1 RETURNING id, allowed) SELECT c.id FROM changed c \
                WHERE c.id = 2 AND c.allowed = 1""");
    }

    private void registerParenthesizedCases() {
        addSql2("SELECT id FROM user u", "SELECT id FROM user u WHERE u.allowed = 1");
        addSql2("(SELECT id FROM user u)", "(SELECT id FROM user u WHERE u.allowed = 1)");
        addSql2("((SELECT id FROM user u))", "((SELECT id FROM user u WHERE u.allowed = 1))");
        addSql2(
                "(SELECT id FROM (SELECT s.id FROM order s) u)",
                "(SELECT id FROM (SELECT s.id FROM order s WHERE s.allowed = 1) u)");
        addSql2("(SELECT id FROM user u) UNION ALL (SELECT id FROM user u)", """
                (SELECT id FROM user u WHERE u.allowed = 1) UNION ALL (SELECT id FROM user u WHERE u.allowed = 1)""");
        addSql3(
                "(SELECT id FROM user u WHERE u.id = 2)", "(SELECT id FROM user u WHERE u.allowed = 1 AND u.id = 2)",
                "(SELECT id FROM user u WHERE u.id = 2 AND u.allowed = 1)");
        addSql3("""
                ((SELECT id FROM user u WHERE u.id = 1) UNION ALL (SELECT id FROM user u WHERE u.id = 2)) \
                ORDER BY 1""", """
                ((SELECT id FROM user u WHERE u.allowed = 1 AND u.id = 1) UNION ALL (SELECT id FROM user u \
                WHERE u.allowed = 1 AND u.id = 2)) ORDER BY 1""", """
                ((SELECT id FROM user u WHERE u.id = 1 AND u.allowed = 1) UNION ALL (SELECT id FROM user u \
                WHERE u.id = 2 AND u.allowed = 1)) ORDER BY 1""");
    }

    @Nested
    class OrPredicate extends GroupingCases {

        OrPredicate() {
            super("OR");
        }
    }

    @Nested
    class XorPredicate extends GroupingCases {

        XorPredicate() {
            super("XOR");
        }
    }

    /**
     * 条件本身带 AND/OR/XOR 时要整体加括号，不能被拆开与原有谓词拉平。
     */
    private abstract static class GroupingCases extends InnerInterceptorTestSupport {

        private final DataPermissionInterceptor interceptor;

        GroupingCases(String operator) {
            interceptor = new DataPermissionInterceptor((table, where, id) -> {
                String prefix = table.getAlias() == null ? "" : table.getAlias().getName() + ".";
                try {
                    return CCJSqlParserUtil
                            .parseCondExpression(prefix + "dept_id = 1 " + operator + " " + prefix + "dept_id = 2");
                } catch (JSQLParserException e) {
                    throw new IllegalStateException(e);
                }
            });
            String permission = "(dept_id = 1 " + operator + " dept_id = 2)";
            addSql3(
                    "SELECT id FROM item WHERE id = 1", "SELECT id FROM item WHERE " + permission + " AND id = 1",
                    "SELECT id FROM item WHERE id = 1 AND " + permission);
        }

        @Override
        protected DataPermissionInterceptor getInterceptor() {
            return interceptor;
        }
    }
}

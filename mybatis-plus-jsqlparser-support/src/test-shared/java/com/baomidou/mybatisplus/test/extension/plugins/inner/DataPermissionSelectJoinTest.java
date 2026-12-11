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
 * 数据权限 SELECT 用例：多表 JOIN 时条件追加到 ON 还是 WHERE。
 * <p>
 * 条件统一取 {@code <别名>.dept_id = 1}，{@code cte_} 前缀表视为已受控不追加。
 *
 * @author hubin
 * @author nieqiurong
 * @since 3.4.1
 */
@Tag("unit")
class DataPermissionSelectJoinTest extends InnerInterceptorTestSupport {

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor(
            (table, where, mappedStatementId) -> {
                if (table.getName().startsWith("cte_")) {
                    return null;
                }
                String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
                return new EqualsTo(new Column(qualifier + ".dept_id"), new LongValue(1));
            });

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return interceptor;
    }

    DataPermissionSelectJoinTest() {
        registerUsingJoinCases();
        registerConditionSubqueryCases();
    }

    private void registerUsingJoinCases() {
        addSql3("SELECT b.id FROM user a INNER JOIN item b USING (link_id) WHERE a.id = 1", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id) WHERE a.dept_id = 1 AND \
                b.dept_id = 1 AND a.id = 1""", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id) WHERE a.id = 1 AND a.dept_id = 1 \
                AND b.dept_id = 1""");
        addSql3("SELECT b.id FROM user a INNER JOIN item b USING (link_id, dept_id) WHERE a.id = 1", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id, dept_id) WHERE a.dept_id = 1 AND \
                b.dept_id = 1 AND a.id = 1""", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id, dept_id) WHERE a.id = 1 AND \
                a.dept_id = 1 AND b.dept_id = 1""");
        addSql3("SELECT b.id FROM user a JOIN item b USING (link_id) WHERE a.id = 1", """
                SELECT b.id FROM user a JOIN item b USING (link_id) WHERE a.dept_id = 1 AND b.dept_id = 1 \
                AND a.id = 1""", """
                SELECT b.id FROM user a JOIN item b USING (link_id) WHERE a.id = 1 AND a.dept_id = 1 AND \
                b.dept_id = 1""");
        addSql3(
                "SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c USING (link_id) WHERE a.id = 1",
                """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c USING (link_id) \
                WHERE a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1 AND a.id = 1""", """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c USING (link_id) \
                WHERE a.id = 1 AND a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1""");
        addSql3(
                "SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c ON b.link_id = c.link_id WHERE a.id = 1",
                """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c ON \
                a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) INNER JOIN order c ON \
                b.link_id = c.link_id AND a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1 WHERE a.id = 1""");
        addSql3("""
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) LEFT JOIN order c ON \
                b.link_id = c.link_id AND c.id = 2 WHERE a.id = 1""", """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) LEFT JOIN order c ON \
                c.dept_id = 1 AND b.link_id = c.link_id AND c.id = 2 WHERE a.dept_id = 1 AND b.dept_id = 1 \
                AND a.id = 1""", """
                SELECT c.id FROM user a INNER JOIN item b USING (link_id) LEFT JOIN order c ON \
                b.link_id = c.link_id AND c.id = 2 AND c.dept_id = 1 WHERE a.id = 1 AND a.dept_id = 1 AND \
                b.dept_id = 1""");
        addSql3("""
                SELECT b.id FROM user a INNER JOIN item b USING (link_id) RIGHT JOIN order c ON \
                b.link_id = c.link_id ORDER BY c.id""", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id) RIGHT JOIN order c ON \
                a.dept_id = 1 AND b.dept_id = 1 AND b.link_id = c.link_id WHERE c.dept_id = 1 ORDER BY c.id""", """
                SELECT b.id FROM user a INNER JOIN item b USING (link_id) RIGHT JOIN order c ON \
                b.link_id = c.link_id AND a.dept_id = 1 AND b.dept_id = 1 WHERE c.dept_id = 1 ORDER BY c.id""");
        addSql3(
                "SELECT c.id FROM (user a INNER JOIN item b USING (link_id)) INNER JOIN order c ON b.link_id = c.link_id WHERE a.id = 1",
                """
                SELECT c.id FROM (user a INNER JOIN item b USING (link_id)) INNER JOIN order c ON \
                a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.id FROM (user a INNER JOIN item b USING (link_id)) INNER JOIN order c ON \
                b.link_id = c.link_id AND a.dept_id = 1 AND b.dept_id = 1 AND c.dept_id = 1 WHERE a.id = 1""");
        addSql3(
                "SELECT c.id FROM user a LEFT JOIN (item b INNER JOIN order c USING (link_id)) ON a.link_id = b.link_id WHERE a.id = 1",
                """
                SELECT c.id FROM user a LEFT JOIN (item b INNER JOIN order c USING (link_id)) ON \
                b.dept_id = 1 AND c.dept_id = 1 AND a.link_id = b.link_id WHERE a.dept_id = 1 AND a.id = 1""", """
                SELECT c.id FROM user a LEFT JOIN (item b INNER JOIN order c USING (link_id)) ON \
                a.link_id = b.link_id AND b.dept_id = 1 AND c.dept_id = 1 WHERE a.id = 1 AND a.dept_id = 1""");
        addSql3("SELECT b.id FROM user a INNER JOIN item b ON a.link_id = b.link_id WHERE a.id = 1", """
                SELECT b.id FROM user a INNER JOIN item b ON a.dept_id = 1 AND b.dept_id = 1 AND \
                a.link_id = b.link_id WHERE a.id = 1""", """
                SELECT b.id FROM user a INNER JOIN item b ON a.link_id = b.link_id AND a.dept_id = 1 AND \
                b.dept_id = 1 WHERE a.id = 1""");
        addSql3(
                "SELECT b.id FROM cte_user a INNER JOIN item b USING (link_id) WHERE a.id = 1", """
                SELECT b.id FROM cte_user a INNER JOIN item b USING (link_id) WHERE b.dept_id = 1 AND a.id = 1""",
                "SELECT b.id FROM cte_user a INNER JOIN item b USING (link_id) WHERE a.id = 1 AND b.dept_id = 1");
    }

    private void registerConditionSubqueryCases() {
        addSql3("SELECT p.id FROM user s CROSS JOIN order p LEFT JOIN item t ON t.order_id = p.id WHERE s.id = 1", """
                SELECT p.id FROM user s CROSS JOIN order p LEFT JOIN item t ON t.dept_id = 1 AND \
                t.order_id = p.id WHERE s.dept_id = 1 AND p.dept_id = 1 AND s.id = 1""", """
                SELECT p.id FROM user s CROSS JOIN order p LEFT JOIN item t ON t.order_id = p.id AND \
                t.dept_id = 1 WHERE s.id = 1 AND s.dept_id = 1 AND p.dept_id = 1""");
        addSql3("SELECT i.id FROM item i LEFT JOIN order o ON o.val = (SELECT val FROM order)", """
                SELECT i.id FROM item i LEFT JOIN order o ON o.dept_id = 1 AND o.val = (SELECT val FROM order \
                WHERE order.dept_id = 1) WHERE i.dept_id = 1""", """
                SELECT i.id FROM item i LEFT JOIN order o ON o.val = (SELECT val FROM order WHERE order.dept_id = 1) \
                AND o.dept_id = 1 WHERE i.dept_id = 1""");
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
     * 每个表各自的条件都要整体括号化，ON 与逗号连接两种形态分别验证。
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
            String permissions = "(a.dept_id = 1 %s a.dept_id = 2) AND (b.dept_id = 1 %s b.dept_id = 2)"
                    .formatted(operator, operator);
            addSql3(
                    "SELECT b.id FROM item a INNER JOIN item b ON a.id = b.id WHERE a.id = 1",
                    "SELECT b.id FROM item a INNER JOIN item b ON " + permissions + " AND a.id = b.id WHERE a.id = 1",
                    "SELECT b.id FROM item a INNER JOIN item b ON a.id = b.id AND " + permissions + " WHERE a.id = 1");
            addSql2(
                    "SELECT a.id FROM item a, item b ORDER BY a.id",
                    "SELECT a.id FROM item a, item b WHERE " + permissions + " ORDER BY a.id");
        }

        @Override
        protected DataPermissionInterceptor getInterceptor() {
            return interceptor;
        }
    }
}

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
 * 数据权限 DELETE 用例：WHERE 子查询与 WITH。
 *
 * @author hubin
 * @author nieqiurong
 * @since 3.4.1
 */
@Tag("unit")
class DataPermissionDeleteTest extends InnerInterceptorTestSupport {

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

    DataPermissionDeleteTest() {
        registerWhereSubqueryCases();
        registerWithCases();
    }

    private void registerWhereSubqueryCases() {
        addSql3("DELETE FROM user u WHERE EXISTS (SELECT 1 FROM order o WHERE o.user_id = u.id)", """
                DELETE FROM user u WHERE u.allowed = 1 AND EXISTS (SELECT 1 FROM order o WHERE o.allowed = 1 \
                AND o.user_id = u.id)""", """
                DELETE FROM user u WHERE EXISTS (SELECT 1 FROM order o WHERE o.user_id = u.id AND \
                o.allowed = 1) AND u.allowed = 1""");
        addSql3("""
                DELETE FROM user u WHERE CASE WHEN EXISTS (SELECT 1 FROM order o WHERE o.user_id = u.id) \
                THEN 1 ELSE 0 END = 1""", """
                DELETE FROM user u WHERE u.allowed = 1 AND CASE WHEN EXISTS (SELECT 1 FROM order o WHERE \
                o.allowed = 1 AND o.user_id = u.id) THEN 1 ELSE 0 END = 1""", """
                DELETE FROM user u WHERE CASE WHEN EXISTS (SELECT 1 FROM order o WHERE o.user_id = u.id \
                AND o.allowed = 1) THEN 1 ELSE 0 END = 1 AND u.allowed = 1""");
        // 子查询里的 cte_ 前缀表视作已受控
        addSql3("DELETE FROM user u WHERE u.id IN (SELECT o.user_id FROM cte_order o)", """
                DELETE FROM user u WHERE u.allowed = 1 AND u.id IN (SELECT o.user_id FROM cte_order o)""", """
                DELETE FROM user u WHERE u.id IN (SELECT o.user_id FROM cte_order o) AND u.allowed = 1""");
        addSql3("DELETE FROM item WHERE EXISTS (SELECT 1 FROM order WHERE order.val = 1)", """
                DELETE FROM item WHERE item.allowed = 1 AND EXISTS (SELECT 1 FROM order WHERE order.allowed = 1 \
                AND order.val = 1)""", """
                DELETE FROM item WHERE EXISTS (SELECT 1 FROM order WHERE order.val = 1 AND order.allowed = 1) AND \
                item.allowed = 1""");
    }

    private void registerWithCases() {
        addSql3("""
                WITH cte_o AS (SELECT id FROM order o WHERE o.user_id = 1) DELETE FROM user u \
                WHERE u.id IN (SELECT c.id FROM cte_o c) AND u.id = 2""", """
                WITH cte_o AS (SELECT id FROM order o WHERE o.allowed = 1 AND o.user_id = 1) DELETE FROM \
                user u WHERE u.allowed = 1 AND u.id IN (SELECT c.id FROM cte_o c) AND u.id = 2""", """
                WITH cte_o AS (SELECT id FROM order o WHERE o.user_id = 1 AND o.allowed = 1) DELETE FROM \
                user u WHERE u.id IN (SELECT c.id FROM cte_o c) AND u.id = 2 AND u.allowed = 1""");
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
                    "DELETE FROM item WHERE id = 1", "DELETE FROM item WHERE " + permission + " AND id = 1",
                    "DELETE FROM item WHERE id = 1 AND " + permission);
        }

        @Override
        protected DataPermissionInterceptor getInterceptor() {
            return interceptor;
        }
    }
}

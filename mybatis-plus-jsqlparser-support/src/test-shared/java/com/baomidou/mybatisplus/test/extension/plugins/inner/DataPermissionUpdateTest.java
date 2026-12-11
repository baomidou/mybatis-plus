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
 * 数据权限 UPDATE 用例：SET 子句子查询、WHERE 子查询与 WITH。
 *
 * @author hubin
 * @author nieqiurong
 * @since 3.4.1
 */
@Tag("unit")
class DataPermissionUpdateTest extends InnerInterceptorTestSupport {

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

    DataPermissionUpdateTest() {
        registerSetSubqueryCases();
        registerWhereSubqueryCases();
        registerWithCases();
    }

    private void registerSetSubqueryCases() {
        addSql3("UPDATE user u SET val = (SELECT max(o.id) FROM order o WHERE o.id = 1) WHERE u.id = 2", """
                UPDATE user u SET val = (SELECT max(o.id) FROM order o WHERE o.allowed = 1 AND o.id = 1) \
                WHERE u.allowed = 1 AND u.id = 2""", """
                UPDATE user u SET val = (SELECT max(o.id) FROM order o WHERE o.id = 1 AND o.allowed = 1) \
                WHERE u.id = 2 AND u.allowed = 1""");
        addSql3("""
                UPDATE user u SET val = (SELECT max(o.id) FROM order o), num = (SELECT max(i.id) \
                FROM item i) WHERE u.id = 1""", """
                UPDATE user u SET val = (SELECT max(o.id) FROM order o WHERE o.allowed = 1), num = \
                (SELECT max(i.id) FROM item i WHERE i.allowed = 1) WHERE u.allowed = 1 AND u.id = 1""", """
                UPDATE user u SET val = (SELECT max(o.id) FROM order o WHERE o.allowed = 1), num = \
                (SELECT max(i.id) FROM item i WHERE i.allowed = 1) WHERE u.id = 1 AND u.allowed = 1""");
        addSql3("UPDATE item SET val = COALESCE((SELECT val FROM order), 0) WHERE id = 1", """
                UPDATE item SET val = COALESCE((SELECT val FROM order WHERE order.allowed = 1), 0) WHERE \
                item.allowed = 1 AND id = 1""", """
                UPDATE item SET val = COALESCE((SELECT val FROM order WHERE order.allowed = 1), 0) WHERE id = 1 \
                AND item.allowed = 1""");
    }

    private void registerWhereSubqueryCases() {
        addSql3("UPDATE user u SET val = 1 WHERE u.id IN (SELECT o.user_id FROM order o WHERE o.id = 2)", """
                UPDATE user u SET val = 1 WHERE u.allowed = 1 AND u.id IN (SELECT o.user_id FROM order o \
                WHERE o.allowed = 1 AND o.id = 2)""", """
                UPDATE user u SET val = 1 WHERE u.id IN (SELECT o.user_id FROM order o WHERE o.id = 2 \
                AND o.allowed = 1) AND u.allowed = 1""");
        // 表名以 cte_ 开头视作已受控，只改写子查询
        addSql3("UPDATE cte_user u SET val = (SELECT max(o.id) FROM order o) WHERE u.id = 1", """
                UPDATE cte_user u SET val = (SELECT max(o.id) FROM order o WHERE o.allowed = 1) WHERE u.id = 1""", """
                UPDATE cte_user u SET val = (SELECT max(o.id) FROM order o WHERE o.allowed = 1) WHERE u.id = 1""");
    }

    private void registerWithCases() {
        addSql3("""
                WITH cte_o AS (SELECT id FROM order o WHERE o.user_id = 1) UPDATE user u SET val = 2 \
                WHERE u.id IN (SELECT c.id FROM cte_o c) AND u.id = 3""", """
                WITH cte_o AS (SELECT id FROM order o WHERE o.allowed = 1 AND o.user_id = 1) UPDATE user u \
                SET val = 2 WHERE u.allowed = 1 AND u.id IN (SELECT c.id FROM cte_o c) AND u.id = 3""", """
                WITH cte_o AS (SELECT id FROM order o WHERE o.user_id = 1 AND o.allowed = 1) UPDATE user u \
                SET val = 2 WHERE u.id IN (SELECT c.id FROM cte_o c) AND u.id = 3 AND u.allowed = 1""");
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
                    "UPDATE item SET val = 1 WHERE id = 1",
                    "UPDATE item SET val = 1 WHERE " + permission + " AND id = 1",
                    "UPDATE item SET val = 1 WHERE id = 1 AND " + permission);
        }

        @Override
        protected DataPermissionInterceptor getInterceptor() {
            return interceptor;
        }
    }
}

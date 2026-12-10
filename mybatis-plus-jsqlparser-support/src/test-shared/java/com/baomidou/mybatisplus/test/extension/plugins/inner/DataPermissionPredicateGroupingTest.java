package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;

@Tag("unit")
class DataPermissionPredicateGroupingTest {

    @Nested
    class OrPredicate extends PredicateCases {

        OrPredicate() {
            super("OR");
        }
    }

    @Nested
    class XorPredicate extends PredicateCases {

        XorPredicate() {
            super("XOR");
        }
    }

    private abstract static class PredicateCases extends BaseMultiTableInnerInterceptorChildrenBaseTest {

        private final DataPermissionInterceptor interceptor;

        PredicateCases(String operator) {
            interceptor = new DataPermissionInterceptor((table, where, id) -> {
                String prefix = table.getAlias() == null ? "" : table.getAlias().getName() + ".";
                String condition = prefix + "dept_id = 1 " + operator + " " + prefix + "dept_id = 2";
                try {
                    return CCJSqlParserUtil.parseCondExpression(condition);
                } catch (JSQLParserException e) {
                    throw new IllegalStateException(e);
                }
            });

            String permission = "(dept_id = 1 " + operator + " dept_id = 2)";
            addSql3(
                    "SELECT id FROM records WHERE tenant_id = 1 AND id = 1",
                    "SELECT id FROM records WHERE " + permission + " AND tenant_id = 1 AND id = 1",
                    "SELECT id FROM records WHERE tenant_id = 1 AND id = 1 AND " + permission);
            addSql3(
                    "UPDATE records SET amount = 77 WHERE tenant_id = 1 AND id = 1",
                    "UPDATE records SET amount = 77 WHERE " + permission + " AND tenant_id = 1 AND id = 1",
                    "UPDATE records SET amount = 77 WHERE tenant_id = 1 AND id = 1 AND " + permission);
            addSql3(
                    "DELETE FROM records WHERE tenant_id = 1 AND id = 1",
                    "DELETE FROM records WHERE " + permission + " AND tenant_id = 1 AND id = 1",
                    "DELETE FROM records WHERE tenant_id = 1 AND id = 1 AND " + permission);

            String permissions = "(a.dept_id = 1 %s a.dept_id = 2) AND (b.dept_id = 1 %s b.dept_id = 2)"
                    .formatted(operator, operator);
            addSql3(
                    "SELECT b.id FROM records a INNER JOIN records b ON a.id = b.id WHERE a.id = 1",
                    "SELECT b.id FROM records a INNER JOIN records b ON " + permissions
                            + " AND a.id = b.id WHERE a.id = 1",
                    "SELECT b.id FROM records a INNER JOIN records b ON a.id = b.id AND " + permissions
                            + " WHERE a.id = 1");
            addSql2(
                    "SELECT a.id FROM records a, records b ORDER BY a.id",
                    "SELECT a.id FROM records a, records b WHERE " + permissions + " ORDER BY a.id");
        }

        @Override
        protected DataPermissionInterceptor getInterceptor() {
            return interceptor;
        }
    }
}

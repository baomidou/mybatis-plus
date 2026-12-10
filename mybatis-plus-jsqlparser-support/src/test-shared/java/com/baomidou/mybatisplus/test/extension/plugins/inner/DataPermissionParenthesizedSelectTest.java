package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.DataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Tag;

@Tag("unit")
class DataPermissionParenthesizedSelectTest extends BaseMultiTableInnerInterceptorChildrenBaseTest {

    private static final DataPermissionHandler HANDLER = (table, where, id) -> {
        try {
            return CCJSqlParserUtil.parseCondExpression(table.getAlias().getName() + ".companyId IN (1, 2, 3)");
        } catch (JSQLParserException e) {
            throw new IllegalStateException(e);
        }
    };

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor(HANDLER);

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return interceptor;
    }

    DataPermissionParenthesizedSelectTest() {
        addSql2(
                "(SELECT r.id FROM (SELECT s.id, s.companyId FROM sys_role s) r)",
                "(SELECT r.id FROM (SELECT s.id, s.companyId FROM sys_role s WHERE s.companyId IN (1, 2, 3)) r)");
        addSql2("SELECT r.id FROM sys_role r", "SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3)");
        addSql2("(SELECT r.id FROM sys_role r)", "(SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3))");
        addSql2(
                "(((SELECT r.id FROM sys_role r)))",
                "(((SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3))))");
        addSql2("(SELECT r.id FROM sys_role r) UNION ALL (SELECT r.id FROM sys_role r)", """
                (SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3)) UNION ALL (SELECT r.id FROM \
                sys_role r WHERE r.companyId IN (1, 2, 3))""");
        addSql2("((SELECT r.id FROM sys_role r) UNION (SELECT r.id FROM sys_role r))", """
                ((SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3)) UNION (SELECT r.id FROM sys_role \
                r WHERE r.companyId IN (1, 2, 3)))""");
        addSql2("""
                (SELECT r.id FROM sys_role r) UNION ALL ((SELECT r.id FROM sys_role r) UNION ALL (SELECT r.id \
                FROM sys_role r))""", """
                (SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3)) UNION ALL ((SELECT r.id FROM \
                sys_role r WHERE r.companyId IN (1, 2, 3)) UNION ALL (SELECT r.id FROM sys_role r WHERE \
                r.companyId IN (1, 2, 3)))""");
        addSql3(
                "(SELECT r.id FROM sys_role r WHERE r.id = 2)",
                "(SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3) AND r.id = 2)",
                "(SELECT r.id FROM sys_role r WHERE r.id = 2 AND r.companyId IN (1, 2, 3))");
        addSql3("""
                ((SELECT r.id FROM sys_role r WHERE r.id = 1) UNION ALL (SELECT r.id FROM sys_role r WHERE r.id \
                = 2)) ORDER BY 1""", """
                ((SELECT r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3) AND r.id = 1) UNION ALL (SELECT \
                r.id FROM sys_role r WHERE r.companyId IN (1, 2, 3) AND r.id = 2)) ORDER BY 1""", """
                ((SELECT r.id FROM sys_role r WHERE r.id = 1 AND r.companyId IN (1, 2, 3)) UNION ALL (SELECT \
                r.id FROM sys_role r WHERE r.id = 2 AND r.companyId IN (1, 2, 3))) ORDER BY 1""");
    }

}

package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Tag;

import java.util.HashMap;
import java.util.Map;

/**
 * 数据权限拦截器测试
 *
 * @author hubin
 * @since 3.4.1 +
 */
@Tag("unit")
public class DataPermissionInterceptorTest extends BaseMultiTableInnerInterceptorChildrenBaseTest {

    private static final String TEST_1 = "com.baomidou.userMapper.selectByUsername";
    private static final String TEST_2 = "com.baomidou.userMapper.selectById";
    private static final String TEST_3 = "com.baomidou.roleMapper.selectByCompanyId";
    private static final String TEST_4 = "com.baomidou.roleMapper.selectById";
    private static final String TEST_5 = "com.baomidou.roleMapper.selectByRoleId";

    /**
     * 这里可以理解为数据库配置的数据权限规则 SQL
     */
    private static final Map<String, String> SQL_SEGMENT_MAP = new HashMap<>() {

        {
            put(TEST_1, "u.username='123' or u.userId IN (1,2,3)");
            put(TEST_2, "u.state=1 and u.amount > 1000");
            put(TEST_3, "r.companyId in (1,2,3)");
            put(TEST_4, "r.username like 'abc%'");
            put(TEST_5, "r.id=1 and r.role_id in (select s.id from sys_role s)");
        }
    };

    private static final DataPermissionInterceptor INTERCEPTOR = new DataPermissionInterceptor(
            (where, mappedStatementId) -> {
                try {
                    String sqlSegment = SQL_SEGMENT_MAP.get(mappedStatementId);
                    Expression sqlSegmentExpression = CCJSqlParserUtil.parseCondExpression(sqlSegment);
                    if (null != where) {
                        if (mappedStatementId.equals(TEST_4)) {
                            // 这里测试返回 OR 条件
                            return new OrExpression(where, sqlSegmentExpression);
                        }
                        return new AndExpression(where, sqlSegmentExpression);
                    }
                    return sqlSegmentExpression;
                } catch (JSQLParserException e) {
                    throw new IllegalStateException("数据权限规则解析失败", e);
                }
            });

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return INTERCEPTOR;
    }

    DataPermissionInterceptorTest() {
        addSql2(
                "select * from sys_user u",
                "SELECT * FROM sys_user u WHERE u.username = '123' OR u.userId IN (1, 2, 3)", TEST_1);
        addSql2("""
                select u.username from sys_user u \
                join sys_user_role r on u.id=r.user_id \
                where r.role_id=3""", """
                SELECT u.username FROM sys_user u \
                JOIN sys_user_role r ON u.id = r.user_id \
                WHERE r.role_id = 3 AND u.state = 1 AND u.amount > 1000""", TEST_2);
        addSql2(
                "select * from sys_role r where r.company_id=6",
                "SELECT * FROM sys_role r WHERE r.company_id = 6 AND r.companyId IN (1, 2, 3)", TEST_3);
        addSql2("""
                select * from sys_role r where r.company_id=6 \
                UNION ALL select * from sys_role r where r.company_id=7""", """
                SELECT * FROM sys_role r WHERE r.company_id = 6 AND r.companyId IN (1, 2, 3) \
                UNION ALL SELECT * FROM sys_role r WHERE r.company_id = 7 AND r.companyId IN (1, 2, 3)""", TEST_3);
        addSql2(
                "select * from sys_role r where r.id=3",
                "SELECT * FROM sys_role r WHERE r.id = 3 OR r.username LIKE 'abc%'", TEST_4);
        addSql2(
                "select * from sys_role r where r.id=3",
                "SELECT * FROM sys_role r WHERE r.id = 3 AND r.id = 1 AND r.role_id IN (SELECT s.id FROM sys_role s)",
                TEST_5);
    }
}

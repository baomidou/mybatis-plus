package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Tag;

import java.util.Map;

/**
 * 数据权限 SELECT 用例：规则按 {@code MappedStatementId} + 表名配置。
 * <p>
 * 条件文本里写的 {@code u.} 前缀会替换成语句中的实际别名，未配置规则的表不追加条件。
 *
 * @author hubin
 * @author houkunlin
 * @since 3.5.2
 */
@Tag("unit")
class DataPermissionSelectRuleTest extends InnerInterceptorTestSupport {

    private static final String SELECT_USER = "com.baomidou.userMapper.selectById";
    private static final String SELECT_USER_ORDER = "com.baomidou.orderMapper.selectUserOrder";
    private static final String SELECT_ORDER = "com.baomidou.orderMapper.selectById";
    private static final String SELECT_ORDER_SUB = "com.baomidou.orderMapper.selectBySubQuery";
    private static final String SELECT_ORDER_DEPT = "com.baomidou.orderMapper.selectByOrDept";
    private static final String SELECT_ORDER_ITEM = "com.baomidou.orderMapper.selectOrderItem";

    /**
     * MappedStatementId → 表名 → 数据权限条件，等价于数据库里配置的规则。
     */
    private static final Map<String, Map<String, String>> RULES = Map.of(
            SELECT_USER, Map.of("user", "u.dept_id = 1"), SELECT_USER_ORDER,
            Map.of("user", "u.dept_id = 1", "order", "r.dept_id = 2"), SELECT_ORDER, Map.of("order", "r.dept_id = 1"),
            SELECT_ORDER_SUB, Map.of("order", "r.dept_id = 1 AND r.id = (select max(id) from order)"),
            SELECT_ORDER_DEPT, Map.of("order", "user_id = 1 OR dept_id = 1"), SELECT_ORDER_ITEM,
            Map.of("order", "o.user_id = 1", "item", "u.dept_id = 2"));

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor((table, where, id) -> {
        Map<String, String> tableRules = RULES.get(id);
        String sqlSegment = tableRules == null ? null : tableRules.get(table.getName());
        if (sqlSegment == null) {
            return null;
        }
        if (table.getAlias() != null) {
            // 替换表别名
            sqlSegment = sqlSegment.replace("u.", table.getAlias().getName() + ".");
        }
        try {
            return CCJSqlParserUtil.parseCondExpression(sqlSegment);
        } catch (JSQLParserException e) {
            throw new IllegalStateException("数据权限规则解析失败", e);
        }
    });

    @Override
    protected DataPermissionInterceptor getInterceptor() {
        return interceptor;
    }

    DataPermissionSelectRuleTest() {
        registerSingleTableCases();
        registerJoinCases();
        registerCteCases();
    }

    private void registerSingleTableCases() {
        addSql2("select * from user u", "SELECT * FROM user u WHERE u.dept_id = 1", SELECT_USER);
        // 右侧表在显式 JOIN 类型下才追加到 ON
        addSql3("select u.id from user u left join order r on u.id = r.user_id where r.id = 2", """
                SELECT u.id FROM user u LEFT JOIN order r ON r.dept_id = 2 AND u.id = r.user_id \
                WHERE u.dept_id = 1 AND r.id = 2""", """
                SELECT u.id FROM user u LEFT JOIN order r ON u.id = r.user_id AND r.dept_id = 2 \
                WHERE r.id = 2 AND u.dept_id = 1""", SELECT_USER_ORDER);
        addSql3("select * from order r where r.id = 1 UNION ALL select * from order r where r.id = 2", """
                SELECT * FROM order r WHERE r.dept_id = 1 AND r.id = 1 \
                UNION ALL SELECT * FROM order r WHERE r.dept_id = 1 AND r.id = 2""", """
                SELECT * FROM order r WHERE r.id = 1 AND r.dept_id = 1 \
                UNION ALL SELECT * FROM order r WHERE r.id = 2 AND r.dept_id = 1""", SELECT_ORDER);
        addSql3(
                "select * from order r where r.id = 3", """
                SELECT * FROM order r WHERE r.dept_id = 1 AND r.id = (SELECT max(id) FROM order) AND r.id = 3""", """
                SELECT * FROM order r WHERE r.id = 3 AND r.dept_id = 1 AND r.id = (SELECT max(id) FROM order)""",
                SELECT_ORDER_SUB);
        // 规则自身带 OR 时整体括号化
        addSql3(
                "select * from order where id = 3", "SELECT * FROM order WHERE (user_id = 1 OR dept_id = 1) AND id = 3",
                "SELECT * FROM order WHERE id = 3 AND (user_id = 1 OR dept_id = 1)", SELECT_ORDER_DEPT);
    }

    private void registerJoinCases() {
        // 派生表 + 窗口函数：别名替换后逐表追加
        addSql3("""
                SELECT t.id FROM (SELECT o.id, row_number() OVER (PARTITION BY o.user_id ORDER BY o.id) AS rn \
                FROM order o LEFT JOIN item i ON o.id = i.order_id) t WHERE t.rn = 1""", """
                SELECT t.id FROM (SELECT o.id, row_number() OVER (PARTITION BY o.user_id ORDER BY o.id) AS rn \
                FROM order o LEFT JOIN item i ON i.dept_id = 2 AND o.id = i.order_id \
                WHERE o.user_id = 1) t WHERE t.rn = 1""", """
                SELECT t.id FROM (SELECT o.id, row_number() OVER (PARTITION BY o.user_id ORDER BY o.id) AS rn \
                FROM order o LEFT JOIN item i ON o.id = i.order_id AND i.dept_id = 2 \
                WHERE o.user_id = 1) t WHERE t.rn = 1""", SELECT_ORDER_ITEM);
    }

    private void registerCteCases() {
        // 规则里写的 u. 前缀替换成实际别名：user 别名 u 保持原样，order 别名 r 变成 r.
        addSql3("WITH t AS (SELECT u.id, r.name FROM user u LEFT JOIN order r ON u.id = r.user_id) SELECT * FROM t", """
                WITH t AS (SELECT u.id, r.name FROM user u LEFT JOIN order r ON r.dept_id = 2 AND \
                u.id = r.user_id WHERE u.dept_id = 1) SELECT * FROM t""", """
                WITH t AS (SELECT u.id, r.name FROM user u LEFT JOIN order r ON u.id = r.user_id AND \
                r.dept_id = 2 WHERE u.dept_id = 1) SELECT * FROM t""", SELECT_USER_ORDER);
    }
}

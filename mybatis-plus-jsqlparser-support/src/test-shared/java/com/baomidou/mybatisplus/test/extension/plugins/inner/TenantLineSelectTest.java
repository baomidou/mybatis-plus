package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 租户条件追加：SELECT 语句，含子查询、JOIN、WITH 与括号/XOR 分组。
 *
 * @author miemie
 * @since 2020-07-30
 */
@Tag("unit")
class TenantLineSelectTest extends InnerInterceptorTestSupport {

    private final TenantLineInnerInterceptor interceptor = createInterceptor();

    TenantLineSelectTest() {
        registerSelectCases();
        registerJoinCases();
        registerUsingJoinCases();
        registerProjectionSubqueryCases();
        registerPredicateSubqueryCases();
        registerWithCases();
        registerDataModifyingCteCases();
        registerXorCases();
    }

    @Override
    protected TenantLineInnerInterceptor getInterceptor() {
        return interceptor;
    }

    private void registerSelectCases() {
        addSql2(
                "SELECT TRIM(LEADING FROM name) FROM user",
                "SELECT Trim( LEADING FROM name ) FROM user WHERE tenant_id = 1");
        // 单表
        addSql3(
                "select * from user where id = ?", "SELECT * FROM user WHERE tenant_id = 1 AND id = ?",
                "SELECT * FROM user WHERE id = ? AND tenant_id = 1");

        addSql3(
                "select * from user where id = ? or name = ?",
                "SELECT * FROM user WHERE tenant_id = 1 AND (id = ? OR name = ?)",
                "SELECT * FROM user WHERE (id = ? OR name = ?) AND tenant_id = 1");

        addSql3(
                "SELECT * FROM user WHERE (id = ? OR name = ?)",
                "SELECT * FROM user WHERE tenant_id = 1 AND (id = ? OR name = ?)",
                "SELECT * FROM user WHERE (id = ? OR name = ?) AND tenant_id = 1");

        /* not */

        addSql3(
                "SELECT * FROM user WHERE not (id = ? OR name = ?)",
                "SELECT * FROM user WHERE tenant_id = 1 AND NOT (id = ? OR name = ?)",
                "SELECT * FROM user WHERE NOT (id = ? OR name = ?) AND tenant_id = 1");

        addSql3(
                "SELECT * FROM user u WHERE not (u.id = ? OR u.name = ?)",
                "SELECT * FROM user u WHERE u.tenant_id = 1 AND NOT (u.id = ? OR u.name = ?)",
                "SELECT * FROM user u WHERE NOT (u.id = ? OR u.name = ?) AND u.tenant_id = 1");

        /* in */

        addSql3("SELECT * FROM user e WHERE e.id IN (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id IN (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id IN (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        // 在最前
        addSql3("SELECT * FROM user e WHERE e.id IN (select e1.id from order e1 where e1.id = ?) and e.id = ?", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id IN (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?""", """
                SELECT * FROM user e WHERE e.id IN (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.id = ? AND e.tenant_id = 1""");

        // 在最后
        addSql3("SELECT * FROM user e WHERE e.id = ? and e.id IN (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id = ? AND e.id IN (SELECT e1.id FROM order e1 \
                WHERE e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id = ? AND e.id IN (SELECT e1.id FROM order e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.tenant_id = 1""");

        // 在中间
        addSql3(
                "SELECT * FROM user e WHERE e.id = ? and e.id IN (select e1.id from order e1 where e1.id = ?) and e.id = ?",
                """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id = ? AND e.id IN (SELECT e1.id FROM order e1 \
                WHERE e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?""", """
                SELECT * FROM user e WHERE e.id = ? AND e.id IN (SELECT e1.id FROM order e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.id = ? AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e WHERE e.id = (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id = (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id = (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id = \
                1) AND e.tenant_id = 1""");

        /* inner not = */

        addSql3("SELECT * FROM user e WHERE not (e.id = (select e1.id from order e1 where e1.id = ?))", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND NOT (e.id = (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?))""", """
                SELECT * FROM user e WHERE NOT (e.id = (SELECT e1.id FROM order e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1)) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e WHERE not (e.id = (select e1.id from order e1 where e1.id = ?) and e.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND NOT (e.id = (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?)""", """
                SELECT * FROM user e WHERE NOT (e.id = (SELECT e1.id FROM order e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.id = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e WHERE EXISTS (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND EXISTS (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE EXISTS (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id = \
                1) AND e.tenant_id = 1""");

        addSql3(
                "SELECT EXISTS (SELECT 1 FROM order e WHERE e.id = ? LIMIT 1)",
                "SELECT EXISTS (SELECT 1 FROM order e WHERE e.tenant_id = 1 AND e.id = ? LIMIT 1)",
                "SELECT EXISTS (SELECT 1 FROM order e WHERE e.id = ? AND e.tenant_id = 1 LIMIT 1)");

        /* NOT EXISTS */

        addSql3("SELECT * FROM user e WHERE NOT EXISTS (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND NOT EXISTS (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE NOT EXISTS (SELECT e1.id FROM order e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.tenant_id = 1""");

        /* >= */

        addSql3("SELECT * FROM user e WHERE e.id >= (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id >= (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id >= (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        /* <= */

        addSql3("SELECT * FROM user e WHERE e.id <= (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id <= (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id <= (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        /* <> */

        addSql3("SELECT * FROM user e WHERE e.id <> (select e1.id from order e1 where e1.id = ?)", """
                SELECT * FROM user e WHERE e.tenant_id = 1 AND e.id <> (SELECT e1.id FROM order e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM user e WHERE e.id <> (SELECT e1.id FROM order e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM (select e.id from user e WHERE e.id = (select e1.id from order e1 where e1.id = ?))", """
                SELECT * FROM (SELECT e.id FROM user e WHERE e.tenant_id = 1 AND e.id = (SELECT e1.id FROM order \
                e1 WHERE e1.tenant_id = 1 AND e1.id = ?))""", """
                SELECT * FROM (SELECT e.id FROM user e WHERE e.id = (SELECT e1.id FROM order e1 WHERE e1.id = ? \
                AND e1.tenant_id = 1) AND e.tenant_id = 1)""");

        addSql3("select t1.col1,(select t2.col2 from order t2 where t1.col1=t2.col1) from user t1", """
                SELECT t1.col1, (SELECT t2.col2 FROM order t2 WHERE t2.tenant_id = 1 AND t1.col1 = t2.col1) FROM user \
                t1 WHERE t1.tenant_id = 1""", """
                SELECT t1.col1, (SELECT t2.col2 FROM order t2 WHERE t1.col1 = t2.col1 AND t2.tenant_id = 1) FROM user \
                t1 WHERE t1.tenant_id = 1""");

        addSql3("""
                SELECT e1.*, IF((SELECT e2.id FROM item e2 WHERE e2.id = 1) = 1, e2.type, e1.type) AS type FROM \
                user e1 WHERE e1.id = ?""", """
                SELECT e1.*, IF((SELECT e2.id FROM item e2 WHERE e2.tenant_id = 1 AND e2.id = 1) = 1, e2.type, \
                e1.type) AS type FROM user e1 WHERE e1.tenant_id = 1 AND e1.id = ?""", """
                SELECT e1.*, IF((SELECT e2.id FROM item e2 WHERE e2.id = 1 AND e2.tenant_id = 1) = 1, e2.type, \
                e1.type) AS type FROM user e1 WHERE e1.id = ? AND e1.tenant_id = 1""");

        addSql3("SELECT id FROM item GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE val > 0)", """
                SELECT id FROM item WHERE tenant_id = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE \
                tenant_id = 1 AND val > 0)""", """
                SELECT id FROM item WHERE tenant_id = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM order WHERE val \
                > 0 AND tenant_id = 1)""");

        addSql2("SELECT id FROM item ORDER BY ABS(id - (SELECT val FROM order))", """
                SELECT id FROM item WHERE tenant_id = 1 ORDER BY ABS(id - (SELECT val FROM order WHERE tenant_id \
                = 1))""");

    }

    private void registerJoinCases() {
        addSql2(
                "SELECT * FROM user a NATURAL JOIN orders b",
                "SELECT * FROM user a NATURAL JOIN orders b WHERE a.tenant_id = 1 AND b.tenant_id = 1");
        addSql2(
                "SELECT * FROM user a NATURAL INNER JOIN orders b",
                "SELECT * FROM user a INNER JOIN orders b WHERE a.tenant_id = 1 AND b.tenant_id = 1");
        addSql2(
                "SELECT * FROM user a INNER JOIN orders b",
                "SELECT * FROM user a INNER JOIN orders b WHERE a.tenant_id = 1 AND b.tenant_id = 1");
        addSql2(
                "SELECT * FROM user a JOIN orders b",
                "SELECT * FROM user a JOIN orders b WHERE a.tenant_id = 1 AND b.tenant_id = 1");
        addSql2(
                "SELECT * FROM user a NATURAL LEFT JOIN orders b",
                "SELECT * FROM user a NATURAL LEFT JOIN orders b WHERE a.tenant_id = 1");

        // left join
        addSql3("SELECT * FROM user e left join order e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = \
                1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e left join order e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = \
                1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e left join order e1 on e1.id = e.id left join item e2 on e1.id = e2.id", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id LEFT JOIN item \
                e2 ON e2.tenant_id = 1 AND e1.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 LEFT JOIN item \
                e2 ON e1.id = e2.id AND e2.tenant_id = 1 WHERE e.tenant_id = 1""");

        // right join
        addSql3(
                "SELECT * FROM user e right join order e1 on e1.id = e.id",
                "SELECT * FROM user e RIGHT JOIN order e1 ON e.tenant_id = 1 AND e1.id = e.id WHERE e1.tenant_id = 1",
                "SELECT * FROM user e RIGHT JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 WHERE e1.tenant_id = 1");

        addSql2(
                "SELECT * FROM cte_item e right join order e1 on e1.id = e.id",
                "SELECT * FROM cte_item e RIGHT JOIN order e1 ON e1.id = e.id WHERE e1.tenant_id = 1");

        addSql3("SELECT * FROM user e right join order e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e.tenant_id = 1 AND e1.id = e.id WHERE e1.tenant_id \
                = 1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e1.tenant_id = 1""");

        addSql3("SELECT * FROM user e right join order e1 on e1.id = e.id right join item e2 on e1.id = e2.id ", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e.tenant_id = 1 AND e1.id = e.id RIGHT JOIN item \
                e2 ON e1.tenant_id = 1 AND e1.id = e2.id WHERE e2.tenant_id = 1""", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 RIGHT JOIN item \
                e2 ON e1.id = e2.id AND e1.tenant_id = 1 WHERE e2.tenant_id = 1""");

        addSql3("SELECT * FROM user e right join order e1 on e1.id = e.id left join item e2 on e1.id = e2.id", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e.tenant_id = 1 AND e1.id = e.id LEFT JOIN item \
                e2 ON e2.tenant_id = 1 AND e1.id = e2.id WHERE e1.tenant_id = 1""", """
                SELECT * FROM user e RIGHT JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 LEFT JOIN item \
                e2 ON e1.id = e2.id AND e2.tenant_id = 1 WHERE e1.tenant_id = 1""");

        addSql3("SELECT * FROM user e left join order e1 on e1.id = e.id right join item e2 on e1.id = e2.id", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id RIGHT JOIN item \
                e2 ON e.tenant_id = 1 AND e1.id = e2.id WHERE e2.tenant_id = 1""", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 RIGHT JOIN item \
                e2 ON e1.id = e2.id AND e.tenant_id = 1 WHERE e2.tenant_id = 1""");

        addSql3("SELECT * FROM user e left join order e1 on e1.id = e.id inner join item e2 on e1.id = e2.id", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id INNER JOIN item \
                e2 ON e.tenant_id = 1 AND e2.tenant_id = 1 AND e1.id = e2.id""", """
                SELECT * FROM user e LEFT JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 INNER JOIN item \
                e2 ON e1.id = e2.id AND e.tenant_id = 1 AND e2.tenant_id = 1""");

        addSql3("select * from (select * from user e) e1 left join item e2 on e1.id = e2.id", """
                SELECT * FROM (SELECT * FROM user e WHERE e.tenant_id = 1) e1 LEFT JOIN item e2 ON e2.tenant_id \
                = 1 AND e1.id = e2.id""", """
                SELECT * FROM (SELECT * FROM user e WHERE e.tenant_id = 1) e1 LEFT JOIN item e2 ON e1.id = \
                e2.id AND e2.tenant_id = 1""");

        addSql2("select * from order e1 left join (select * from item e2) e22 on e1.id = e22.id", """
                SELECT * FROM order e1 LEFT JOIN (SELECT * FROM item e2 WHERE e2.tenant_id = 1) e22 ON e1.id = \
                e22.id WHERE e1.tenant_id = 1""");

        addSql3(
                "select * FROM (order e1 right JOIN item e2 ON e1.id = e2.id)",
                "SELECT * FROM (order e1 RIGHT JOIN item e2 ON e1.tenant_id = 1 AND e1.id = e2.id) WHERE e2.tenant_id = 1",
                "SELECT * FROM (order e1 RIGHT JOIN item e2 ON e1.id = e2.id AND e1.tenant_id = 1) WHERE e2.tenant_id = 1");

        addSql3(
                "select * FROM (order e1 LEFT JOIN item e2 ON e1.id = e2.id)",
                "SELECT * FROM (order e1 LEFT JOIN item e2 ON e2.tenant_id = 1 AND e1.id = e2.id) WHERE e1.tenant_id = 1",
                "SELECT * FROM (order e1 LEFT JOIN item e2 ON e1.id = e2.id AND e2.tenant_id = 1) WHERE e1.tenant_id = 1");

        addSql3("select * FROM (order e1 LEFT JOIN item e2 ON e1.id = e2.id) right join user e3 on e1.id = e3.id", """
                SELECT * FROM (order e1 LEFT JOIN item e2 ON e2.tenant_id = 1 AND e1.id = e2.id) RIGHT JOIN \
                user e3 ON e1.tenant_id = 1 AND e1.id = e3.id WHERE e3.tenant_id = 1""", """
                SELECT * FROM (order e1 LEFT JOIN item e2 ON e1.id = e2.id AND e2.tenant_id = 1) RIGHT JOIN \
                user e3 ON e1.id = e3.id AND e1.tenant_id = 1 WHERE e3.tenant_id = 1""");

        addSql3("select * FROM user e LEFT JOIN (order e1 right join item e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM user e LEFT JOIN (order e1 RIGHT JOIN item e2 ON e1.tenant_id = 1 AND e1.id = \
                e2.id) ON e2.tenant_id = 1 AND e.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM user e LEFT JOIN (order e1 RIGHT JOIN item e2 ON e1.id = e2.id AND e1.tenant_id \
                = 1) ON e.id = e2.id AND e2.tenant_id = 1 WHERE e.tenant_id = 1""");

        addSql3("select * FROM user e LEFT JOIN (order e1 left join item e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM user e LEFT JOIN (order e1 LEFT JOIN item e2 ON e2.tenant_id = 1 AND e1.id = \
                e2.id) ON e1.tenant_id = 1 AND e.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM user e LEFT JOIN (order e1 LEFT JOIN item e2 ON e1.id = e2.id AND e2.tenant_id \
                = 1) ON e.id = e2.id AND e1.tenant_id = 1 WHERE e.tenant_id = 1""");

        addSql3("select * FROM user e RIGHT JOIN (order e1 left join item e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM user e RIGHT JOIN (order e1 LEFT JOIN item e2 ON e2.tenant_id = 1 AND e1.id = \
                e2.id) ON e.tenant_id = 1 AND e.id = e2.id WHERE e1.tenant_id = 1""", """
                SELECT * FROM user e RIGHT JOIN (order e1 LEFT JOIN item e2 ON e1.id = e2.id AND e2.tenant_id \
                = 1) ON e.id = e2.id AND e.tenant_id = 1 WHERE e1.tenant_id = 1""");

        // 多个 on 尾缀的
        addSql3("SELECT * FROM user a INNER JOIN orders b INNER JOIN item c ON c.id = b.id ON b.id = a.id", """
                SELECT * FROM user a INNER JOIN orders b INNER JOIN item c ON c.tenant_id = 1 AND c.id = b.id \
                ON a.tenant_id = 1 AND b.tenant_id = 1 AND b.id = a.id""", """
                SELECT * FROM user a INNER JOIN orders b INNER JOIN item c ON c.id = b.id AND c.tenant_id = 1 \
                ON b.id = a.id AND a.tenant_id = 1 AND b.tenant_id = 1""");

        addSql3("""
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN item e2 ON e2.id = e1.id ON e1.id = e.id \
                WHERE (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN item e2 ON e2.tenant_id = 1 AND e2.id = \
                e1.id ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 AND (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN item e2 ON e2.id = e1.id AND e2.tenant_id = \
                1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR e.NAME = ?) AND e.tenant_id = 1""");

        addSql3("""
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN cte_user e2 ON e2.id = e1.id ON e1.id = e.id \
                WHERE (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN cte_user e2 ON e2.id = e1.id ON e1.tenant_id \
                = 1 AND e1.id = e.id WHERE e.tenant_id = 1 AND (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM user e LEFT JOIN order e1 LEFT JOIN cte_user e2 ON e2.id = e1.id ON e1.id = e.id \
                AND e1.tenant_id = 1 WHERE (e.id = ? OR e.NAME = ?) AND e.tenant_id = 1""");

        // inner join
        addSql3("SELECT * FROM user e inner join order e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM user e INNER JOIN order e1 ON e.tenant_id = 1 AND e1.tenant_id = 1 AND e1.id = \
                e.id WHERE e.id = ? OR e.name = ?""", """
                SELECT * FROM user e INNER JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 AND e1.tenant_id = \
                1 WHERE e.id = ? OR e.name = ?""");

        addSql3("SELECT * FROM user e inner join order e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM user e INNER JOIN order e1 ON e.tenant_id = 1 AND e1.tenant_id = 1 AND e1.id = \
                e.id WHERE (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e INNER JOIN order e1 ON e1.id = e.id AND e.tenant_id = 1 AND e1.tenant_id = \
                1 WHERE (e.id = ? OR e.name = ?)""");

        // ignore table
        addSql3(
                "SELECT * FROM user e inner join cte_item w1 on w1.id = e.id WHERE (e.id = ? OR e.name = ?)",
                "SELECT * FROM user e INNER JOIN cte_item w1 ON e.tenant_id = 1 AND w1.id = e.id WHERE (e.id = ? OR e.name = ?)",
                "SELECT * FROM user e INNER JOIN cte_item w1 ON w1.id = e.id AND e.tenant_id = 1 WHERE (e.id = ? OR e.name = ?)");

        // 隐式内连接
        addSql3(
                "SELECT * FROM user e,order e1 WHERE e.id = e1.id",
                "SELECT * FROM user e, order e1 WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM user e, order e1 WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        // 隐式内连接
        addSql3(
                "SELECT * FROM user a, cte_order b WHERE a.id = b.id",
                "SELECT * FROM user a, cte_order b WHERE a.tenant_id = 1 AND a.id = b.id",
                "SELECT * FROM user a, cte_order b WHERE a.id = b.id AND a.tenant_id = 1");

        addSql2(
                "SELECT * FROM cte_user a, cte_order b WHERE a.id = b.id",
                "SELECT * FROM cte_user a, cte_order b WHERE a.id = b.id");

        // SubJoin with 隐式内连接
        addSql3(
                "SELECT * FROM (user e,order e1) WHERE e.id = e1.id",
                "SELECT * FROM (user e, order e1) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM (user e, order e1) WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        addSql3("SELECT * FROM ((user e,order e1),item e2) WHERE e.id = e1.id and e.id = e2.id", """
                SELECT * FROM ((user e, order e1), item e2) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND \
                e2.tenant_id = 1 AND e.id = e1.id AND e.id = e2.id""", """
                SELECT * FROM ((user e, order e1), item e2) WHERE e.id = e1.id AND e.id = e2.id AND \
                e.tenant_id = 1 AND e1.tenant_id = 1 AND e2.tenant_id = 1""");

        addSql3("SELECT * FROM (user e,(order e1,item e2)) WHERE e.id = e1.id and e.id = e2.id", """
                SELECT * FROM (user e, (order e1, item e2)) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND \
                e2.tenant_id = 1 AND e.id = e1.id AND e.id = e2.id""", """
                SELECT * FROM (user e, (order e1, item e2)) WHERE e.id = e1.id AND e.id = e2.id AND \
                e.tenant_id = 1 AND e1.tenant_id = 1 AND e2.tenant_id = 1""");

        // 沙雕的括号写法
        addSql3(
                "SELECT * FROM (((user e,order e1))) WHERE e.id = e1.id",
                "SELECT * FROM (((user e, order e1))) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM (((user e, order e1))) WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        // join
        addSql3("SELECT * FROM user e join order e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM user e JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 \
                AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM user e join order e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM user e JOIN order e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 \
                AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM user e JOIN order e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT a.id FROM item a LEFT JOIN order s ON s.val = (SELECT val FROM order)", """
                SELECT a.id FROM item a LEFT JOIN order s ON s.tenant_id = 1 AND s.val = (SELECT val FROM order \
                WHERE tenant_id = 1) WHERE a.tenant_id = 1""", """
                SELECT a.id FROM item a LEFT JOIN order s ON s.val = (SELECT val FROM order WHERE tenant_id = 1) \
                AND s.tenant_id = 1 WHERE a.tenant_id = 1""");

    }

    private void registerUsingJoinCases() {
        addSql3("SELECT b.amount FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1 AND a.tenant_id \
                = 1 AND b.tenant_id = 1""");

        addSql3("SELECT b.amount FROM user a INNER JOIN order b USING (link_id, tenant_id) WHERE a.id = 1", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id, tenant_id) WHERE a.tenant_id = \
                1 AND b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id, tenant_id) WHERE a.id = 1 AND \
                a.tenant_id = 1 AND b.tenant_id = 1""");

        addSql3(
                "SELECT b.amount FROM user a JOIN order b USING (link_id) WHERE a.id = 1",
                "SELECT b.amount FROM user a JOIN order b USING (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND a.id = 1",
                "SELECT b.amount FROM user a JOIN order b USING (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1");

        addSql3("SELECT b.amount FROM user a JOIN order b USING (link_id, tenant_id) WHERE a.id = 1", """
                SELECT b.amount FROM user a JOIN order b USING (link_id, tenant_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM user a JOIN order b USING (link_id, tenant_id) WHERE a.id = 1 AND \
                a.tenant_id = 1 AND b.tenant_id = 1""");

        addSql3(
                "SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c USING (link_id) WHERE a.id = 1",
                """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c USING \
                (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND a.id = 1""", """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c USING \
                (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1""");

        addSql3("""
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c ON \
                b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) INNER JOIN item c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1""");

        addSql3("""
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) LEFT JOIN item c ON \
                b.link_id = c.link_id AND c.id = 23 WHERE a.id = 1""", """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) LEFT JOIN item c ON \
                c.tenant_id = 1 AND b.link_id = c.link_id AND c.id = 23 WHERE a.tenant_id = 1 AND b.tenant_id = 1 \
                AND a.id = 1""", """
                SELECT c.amount FROM user a INNER JOIN order b USING (link_id) LEFT JOIN item c ON \
                b.link_id = c.link_id AND c.id = 23 AND c.tenant_id = 1 WHERE a.id = 1 AND a.tenant_id = 1 AND \
                b.tenant_id = 1""");

        addSql3("""
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id) RIGHT JOIN item c ON \
                b.link_id = c.link_id ORDER BY c.id""", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id) RIGHT JOIN item c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND b.link_id = c.link_id WHERE c.tenant_id = 1 ORDER BY c.id""", """
                SELECT b.amount FROM user a INNER JOIN order b USING (link_id) RIGHT JOIN item c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 WHERE c.tenant_id = 1 ORDER BY c.id""");

        addSql3("""
                SELECT c.amount FROM (user a INNER JOIN order b USING (link_id)) INNER JOIN item c ON \
                b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM (user a INNER JOIN order b USING (link_id)) INNER JOIN item c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM (user a INNER JOIN order b USING (link_id)) INNER JOIN item c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1""");

        addSql3("""
                SELECT c.amount FROM user a LEFT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                a.link_id = b.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM user a LEFT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                b.tenant_id = 1 AND c.tenant_id = 1 AND a.link_id = b.link_id WHERE a.tenant_id = 1 AND a.id = 1""", """
                SELECT c.amount FROM user a LEFT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                a.link_id = b.link_id AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1 AND a.tenant_id = 1""");

        addSql3("""
                SELECT c.amount FROM user a RIGHT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                a.link_id = b.link_id ORDER BY c.id""", """
                SELECT c.amount FROM user a RIGHT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                a.tenant_id = 1 AND a.link_id = b.link_id WHERE b.tenant_id = 1 AND c.tenant_id = 1 ORDER BY c.id""", """
                SELECT c.amount FROM user a RIGHT JOIN (order b INNER JOIN item c USING (link_id)) ON \
                a.link_id = b.link_id AND a.tenant_id = 1 WHERE b.tenant_id = 1 AND c.tenant_id = 1 ORDER BY c.id""");

        addSql3("SELECT b.amount FROM user a INNER JOIN order b ON a.link_id = b.link_id WHERE a.id = 1", """
                SELECT b.amount FROM user a INNER JOIN order b ON a.tenant_id = 1 AND b.tenant_id = 1 AND \
                a.link_id = b.link_id WHERE a.id = 1""", """
                SELECT b.amount FROM user a INNER JOIN order b ON a.link_id = b.link_id AND a.tenant_id = 1 \
                AND b.tenant_id = 1 WHERE a.id = 1""");

        addSql3(
                "SELECT * FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1",
                "SELECT * FROM user a INNER JOIN order b USING (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND a.id = 1",
                "SELECT * FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1");

        addSql3("SELECT link_id FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1", """
                SELECT link_id FROM user a INNER JOIN order b USING (link_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT link_id FROM user a INNER JOIN order b USING (link_id) WHERE a.id = 1 AND a.tenant_id = \
                1 AND b.tenant_id = 1""");

        addSql3(
                "SELECT b.amount FROM cte_user a INNER JOIN order b USING (link_id) WHERE a.id = 3",
                "SELECT b.amount FROM cte_user a INNER JOIN order b USING (link_id) WHERE b.tenant_id = 1 AND a.id = 3",
                "SELECT b.amount FROM cte_user a INNER JOIN order b USING (link_id) WHERE a.id = 3 AND b.tenant_id = 1");

    }

    private void registerProjectionSubqueryCases() {
        addSql2(
                "SELECT STRING_AGG(name, ',' ORDER BY id) OVER () FROM user",
                "SELECT STRING_AGG(name, ',' ORDER BY id) OVER () FROM user WHERE tenant_id = 1");
        addSql2("SELECT COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM role)) FROM user", """
                SELECT COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM role WHERE tenant_id = 1)) FROM user \
                WHERE tenant_id = 1""");
        addSql2("SELECT SUM(id) OVER (PARTITION BY (SELECT id FROM dept) ORDER BY (SELECT id FROM role)) FROM user", """
                SELECT SUM(id) OVER (PARTITION BY (SELECT id FROM dept WHERE tenant_id = 1) \
                ORDER BY (SELECT id FROM role WHERE tenant_id = 1)) FROM user WHERE tenant_id = 1""");
        addSql2("SELECT PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY (SELECT id FROM role)) FROM user", """
                SELECT PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY (SELECT id FROM role WHERE tenant_id = 1)) \
                FROM user WHERE tenant_id = 1""");
        addSql2("SELECT MAX(id) KEEP (DENSE_RANK FIRST ORDER BY (SELECT id FROM role)) OVER () FROM user", """
                SELECT MAX(id) KEEP (DENSE_RANK FIRST ORDER BY (SELECT id FROM role WHERE tenant_id = 1)) \
                OVER () FROM user WHERE tenant_id = 1""");
        addSql2("""
                SELECT SUM(id) OVER (ORDER BY id ROWS BETWEEN (SELECT n FROM a) PRECEDING \
                AND (SELECT n FROM b) FOLLOWING) FROM user""", """
                SELECT SUM(id) OVER (ORDER BY id ROWS BETWEEN (SELECT n FROM a WHERE tenant_id = 1) PRECEDING \
                AND (SELECT n FROM b WHERE tenant_id = 1) FOLLOWING) FROM user WHERE tenant_id = 1""");
        addSql2("SELECT TRIM(BOTH '0' FROM (SELECT MAX(name) FROM role)) FROM user", """
                SELECT Trim( BOTH '0' FROM (SELECT MAX(name) FROM role WHERE tenant_id = 1) ) FROM user \
                WHERE tenant_id = 1""");
        addSql2("SELECT CONVERT((SELECT MAX(name) FROM role) USING utf8) FROM user", """
                SELECT CONVERT( (SELECT MAX(name) FROM role WHERE tenant_id = 1) USING utf8 ) FROM user \
                WHERE tenant_id = 1""");
        addSql3(
                "SELECT (SELECT val FROM order) FROM item WHERE id = 1",
                "SELECT (SELECT val FROM order WHERE tenant_id = 1) FROM item WHERE tenant_id = 1 AND id = 1",
                "SELECT (SELECT val FROM order WHERE tenant_id = 1) FROM item WHERE id = 1 AND tenant_id = 1");

        addSql3(
                "SELECT (SELECT val FROM order) + 0 FROM item WHERE id = 1",
                "SELECT (SELECT val FROM order WHERE tenant_id = 1) + 0 FROM item WHERE tenant_id = 1 AND id = 1",
                "SELECT (SELECT val FROM order WHERE tenant_id = 1) + 0 FROM item WHERE id = 1 AND tenant_id = 1");

        addSql3("SELECT CASE WHEN id = 1 THEN (SELECT val FROM order) ELSE 0 END FROM item WHERE id = 1", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM order WHERE tenant_id = 1) ELSE 0 END FROM item \
                WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM order WHERE tenant_id = 1) ELSE 0 END FROM item \
                WHERE id = 1 AND tenant_id = 1""");

        addSql3("SELECT CASE WHEN (SELECT val FROM order) > 0 THEN 1 ELSE 0 END FROM item WHERE id = 1", """
                SELECT CASE WHEN (SELECT val FROM order WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 END FROM item \
                WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN (SELECT val FROM order WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 END FROM item \
                WHERE id = 1 AND tenant_id = 1""");

        addSql3("SELECT CAST((SELECT val FROM order) AS INTEGER) FROM item WHERE id = 1", """
                SELECT CAST((SELECT val FROM order WHERE tenant_id = 1) AS INTEGER) FROM item WHERE tenant_id = 1 \
                AND id = 1""", """
                SELECT CAST((SELECT val FROM order WHERE tenant_id = 1) AS INTEGER) FROM item WHERE id = 1 AND \
                tenant_id = 1""");

        addSql3("SELECT COALESCE((SELECT val FROM order) + 0, 0) FROM item WHERE id = 1", """
                SELECT COALESCE((SELECT val FROM order WHERE tenant_id = 1) + 0, 0) FROM item WHERE tenant_id = 1 \
                AND id = 1""", """
                SELECT COALESCE((SELECT val FROM order WHERE tenant_id = 1) + 0, 0) FROM item WHERE id = 1 AND \
                tenant_id = 1""");

        addSql3("SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM order) ELSE 0 END) FROM item WHERE id = 1", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM order WHERE tenant_id = 1) ELSE 0 END) FROM \
                item WHERE tenant_id = 1 AND id = 1""", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM order WHERE tenant_id = 1) ELSE 0 END) FROM \
                item WHERE id = 1 AND tenant_id = 1""");

        addSql3(
                "SELECT -(-(SELECT val FROM order)) FROM item WHERE id = 1",
                "SELECT -(-(SELECT val FROM order WHERE tenant_id = 1)) FROM item WHERE tenant_id = 1 AND id = 1",
                "SELECT -(-(SELECT val FROM order WHERE tenant_id = 1)) FROM item WHERE id = 1 AND tenant_id = 1");

        addSql3("SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE val > 0) THEN 1 ELSE 0 END FROM item WHERE id = 1", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE tenant_id = 1 AND val > 0) THEN 1 ELSE 0 END \
                FROM item WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM order WHERE val > 0 AND tenant_id = 1) THEN 1 ELSE 0 END \
                FROM item WHERE id = 1 AND tenant_id = 1""");

        addSql3(
                "SELECT ABS((SELECT val FROM cte_order) + 0) FROM item WHERE id = 1",
                "SELECT ABS((SELECT val FROM cte_order) + 0) FROM item WHERE tenant_id = 1 AND id = 1",
                "SELECT ABS((SELECT val FROM cte_order) + 0) FROM item WHERE id = 1 AND tenant_id = 1");

    }

    private void registerPredicateSubqueryCases() {
        for (String comparison : new String[]{"= ANY", "> ALL", "< SOME"}) {
            String predicate = "id " + comparison + "(SELECT user_id FROM role WHERE tenant_id = 1)";
            addSql3(
                    "SELECT id FROM user WHERE id " + comparison + " (SELECT user_id FROM role)",
                    "SELECT id FROM user WHERE tenant_id = 1 AND " + predicate,
                    "SELECT id FROM user WHERE " + predicate + " AND tenant_id = 1");
        }

        addSql3("SELECT id FROM item WHERE COALESCE((SELECT val FROM order), 0) > 0", """
                SELECT id FROM item WHERE tenant_id = 1 AND COALESCE((SELECT val FROM order WHERE tenant_id = 1), \
                0) > 0""", """
                SELECT id FROM item WHERE COALESCE((SELECT val FROM order WHERE tenant_id = 1), 0) > 0 AND \
                tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE CAST((SELECT val FROM order) AS INTEGER) > 0", """
                SELECT id FROM item WHERE tenant_id = 1 AND CAST((SELECT val FROM order WHERE tenant_id = 1) AS \
                INTEGER) > 0""", """
                SELECT id FROM item WHERE CAST((SELECT val FROM order WHERE tenant_id = 1) AS INTEGER) > 0 AND \
                tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE CASE WHEN (SELECT val FROM order) > 0 THEN 1 ELSE 0 END = 1", """
                SELECT id FROM item WHERE tenant_id = 1 AND CASE WHEN (SELECT val FROM order WHERE tenant_id = 1) \
                > 0 THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM item WHERE CASE WHEN (SELECT val FROM order WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 \
                END = 1 AND tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE (SELECT val FROM order) BETWEEN 1 AND 2", """
                SELECT id FROM item WHERE tenant_id = 1 AND (SELECT val FROM order WHERE tenant_id = 1) BETWEEN 1 \
                AND 2""", """
                SELECT id FROM item WHERE (SELECT val FROM order WHERE tenant_id = 1) BETWEEN 1 AND 2 AND \
                tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE 1 BETWEEN 0 AND (SELECT val FROM order)", """
                SELECT id FROM item WHERE tenant_id = 1 AND 1 BETWEEN 0 AND (SELECT val FROM order WHERE \
                tenant_id = 1)""", """
                SELECT id FROM item WHERE 1 BETWEEN 0 AND (SELECT val FROM order WHERE tenant_id = 1) AND \
                tenant_id = 1""");

        addSql3(
                "SELECT id FROM item WHERE (SELECT val FROM order) IN (1, 2)",
                "SELECT id FROM item WHERE tenant_id = 1 AND (SELECT val FROM order WHERE tenant_id = 1) IN (1, 2)",
                "SELECT id FROM item WHERE (SELECT val FROM order WHERE tenant_id = 1) IN (1, 2) AND tenant_id = 1");

        addSql3(
                "SELECT id FROM item WHERE 1 IN ((SELECT val FROM order), 2)",
                "SELECT id FROM item WHERE tenant_id = 1 AND 1 IN ((SELECT val FROM order WHERE tenant_id = 1), 2)",
                "SELECT id FROM item WHERE 1 IN ((SELECT val FROM order WHERE tenant_id = 1), 2) AND tenant_id = 1");

        addSql3(
                "SELECT id FROM item WHERE (SELECT val FROM order) > 0",
                "SELECT id FROM item WHERE tenant_id = 1 AND (SELECT val FROM order WHERE tenant_id = 1) > 0",
                "SELECT id FROM item WHERE (SELECT val FROM order WHERE tenant_id = 1) > 0 AND tenant_id = 1");

        addSql3("SELECT id FROM item WHERE (SELECT val FROM order WHERE val > 0) IS NOT NULL", """
                SELECT id FROM item WHERE tenant_id = 1 AND (SELECT val FROM order WHERE tenant_id = 1 AND val > \
                0) IS NOT NULL""", """
                SELECT id FROM item WHERE (SELECT val FROM order WHERE val > 0 AND tenant_id = 1) IS NOT NULL AND \
                tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE id IN (SELECT tenant_id FROM order WHERE val > 0)", """
                SELECT id FROM item WHERE tenant_id = 1 AND id IN (SELECT tenant_id FROM order WHERE tenant_id = \
                1 AND val > 0)""", """
                SELECT id FROM item WHERE id IN (SELECT tenant_id FROM order WHERE val > 0 AND tenant_id = 1) AND \
                tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE CASE WHEN EXISTS (SELECT 1 FROM order WHERE val > 0) THEN 1 ELSE 0 END = 1", """
                SELECT id FROM item WHERE tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM order WHERE tenant_id \
                = 1 AND val > 0) THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM item WHERE CASE WHEN EXISTS (SELECT 1 FROM order WHERE val > 0 AND tenant_id = 1) \
                THEN 1 ELSE 0 END = 1 AND tenant_id = 1""");

        addSql3("SELECT id FROM item WHERE EXISTS (SELECT 1 FROM order WHERE val > 0)", """
                SELECT id FROM item WHERE tenant_id = 1 AND EXISTS (SELECT 1 FROM order WHERE tenant_id = 1 AND \
                val > 0)""", """
                SELECT id FROM item WHERE EXISTS (SELECT 1 FROM order WHERE val > 0 AND tenant_id = 1) AND \
                tenant_id = 1""");

    }

    private void registerWithCases() {
        addSql2(
                "with cte_user as (select * from user) select * from cte_user",
                "WITH cte_user AS (SELECT * FROM user WHERE tenant_id = 1) SELECT * FROM cte_user");

        addSql2("SELECT id FROM (WITH q AS (SELECT id, tenant_id FROM item s) SELECT id FROM q) t", """
                SELECT id FROM (WITH q AS (SELECT id, tenant_id FROM item s WHERE s.tenant_id = 1) SELECT id FROM \
                q WHERE tenant_id = 1) t""");

        addSql3("SELECT id FROM item WHERE id IN (WITH q AS (SELECT id, tenant_id FROM item s) SELECT id FROM q)", """
                SELECT id FROM item WHERE tenant_id = 1 AND id IN (WITH q AS (SELECT id, tenant_id FROM item s \
                WHERE s.tenant_id = 1) SELECT id FROM q WHERE tenant_id = 1)""", """
                SELECT id FROM item WHERE id IN (WITH q AS (SELECT id, tenant_id FROM item s WHERE s.tenant_id = \
                1) SELECT id FROM q WHERE tenant_id = 1) AND tenant_id = 1""");

        addSql2("(WITH q AS (SELECT id, tenant_id FROM item s) SELECT id FROM q)", """
                (WITH q AS (SELECT id, tenant_id FROM item s WHERE s.tenant_id = 1) SELECT id FROM q WHERE \
                tenant_id = 1)""");

        addSql2("WITH r AS (WITH q AS (SELECT id, tenant_id FROM item s) SELECT * FROM q) SELECT id FROM r", """
                WITH r AS (WITH q AS (SELECT id, tenant_id FROM item s WHERE s.tenant_id = 1) SELECT * FROM q \
                WHERE tenant_id = 1) SELECT id FROM r WHERE tenant_id = 1""");

        addSql2("(WITH q AS (SELECT id, tenant_id FROM item s) SELECT id FROM q UNION SELECT 1)", """
                (WITH q AS (SELECT id, tenant_id FROM item s WHERE s.tenant_id = 1) SELECT id FROM q WHERE \
                tenant_id = 1 UNION SELECT 1)""");

    }

    private void registerDataModifyingCteCases() {
        addSql3IfSupportsDataModifyingCte("""
                WITH changed AS (DELETE FROM item WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.id > ?""", """
                WITH changed AS (DELETE FROM item WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.tenant_id = 1 AND c.id > ?""", """
                WITH changed AS (DELETE FROM item WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.id > ? AND c.tenant_id = 1""");

    }

    private void registerXorCases() {
        // XOR 的优先级低于 AND，追加租户条件时需要为原条件加括号。
        addSql3(
                "SELECT id FROM item WHERE 1 XOR 0", "SELECT id FROM item WHERE tenant_id = 1 AND (1 XOR 0)",
                "SELECT id FROM item WHERE (1 XOR 0) AND tenant_id = 1");

        addSql3(
                "SELECT id FROM item WHERE status = 1 XOR archived = 1",
                "SELECT id FROM item WHERE tenant_id = 1 AND (status = 1 XOR archived = 1)",
                "SELECT id FROM item WHERE (status = 1 XOR archived = 1) AND tenant_id = 1");

        addSql3(
                "SELECT id FROM item WHERE (1 XOR 0)", "SELECT id FROM item WHERE tenant_id = 1 AND (1 XOR 0)",
                "SELECT id FROM item WHERE (1 XOR 0) AND tenant_id = 1");

        addSql3(
                "SELECT id FROM item WHERE id = 1 OR name = 'a'",
                "SELECT id FROM item WHERE tenant_id = 1 AND (id = 1 OR name = 'a')",
                "SELECT id FROM item WHERE (id = 1 OR name = 'a') AND tenant_id = 1");

    }

    private static TenantLineInnerInterceptor createInterceptor() {
        return new TenantLineInnerInterceptor(new TenantLineHandler() {

            private boolean ignoreFirst;// 需要执行 getTenantId 前必须先执行 ignoreTable

            @Override
            public Expression getTenantId() {
                assertThat(ignoreFirst).isEqualTo(true);
                ignoreFirst = false;
                return new LongValue(1);
            }

            @Override
            public boolean ignoreTable(String tableName) {
                ignoreFirst = true;
                return tableName.startsWith("cte_");
            }
        });
    }
}

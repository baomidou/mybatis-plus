package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.test.extension.parser.JSqlParserRenderings;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-07-30
 */
@Tag("unit")
class TenantLineInnerInterceptorTest extends BaseMultiTableInnerInterceptorChildrenBaseTest {

    private final TenantLineInnerInterceptor interceptor = createInterceptor();

    TenantLineInnerInterceptorTest() {
        registerSqlCases();
    }

    @Override
    protected TenantLineInnerInterceptor getInterceptor() {
        return interceptor;
    }

    void registerSqlCases() {
        registerUnionAndDataModifyingCteCases();
        registerUsingJoinCases();
        registerDmlSubqueryCases();
        registerInsertAndDmlCases();
        registerSelectCases();
        registerProjectionSubqueryCases();
        registerPredicateSubqueryCases();
        registerXorCases();
        registerJoinCases();
        registerWithAndDuplicateKeyCases();
    }

    private void registerUnionAndDataModifyingCteCases() {
        String unionExpected = """
                INSERT INTO entity (id, tenant_id) SELECT id, tenant_id FROM entity2 WHERE tenant_id = 1 %s SELECT \
                id, tenant_id FROM entity3 WHERE tenant_id = 1""".formatted(JSqlParserRenderings.UNION_ALL);
        addSql2("insert into entity (id) select id from entity2 union all select id from entity3", unionExpected);
        addSql2IfSupportsDataModifyingCte(
                "WITH with_as_changed AS (DELETE FROM secrets WHERE secret = ? RETURNING account_id) UPDATE accounts SET balance = ?",
                """
                WITH with_as_changed AS (DELETE FROM secrets WHERE secret = ? RETURNING account_id) UPDATE accounts \
                SET balance = ? WHERE tenant_id = 1""");
        addSql2IfSupportsDataModifyingCte(
                "WITH with_as_changed AS (DELETE FROM secrets WHERE secret = ? RETURNING account_id) DELETE FROM accounts",
                """
                WITH with_as_changed AS (DELETE FROM secrets WHERE secret = ? RETURNING account_id) DELETE FROM \
                accounts WHERE tenant_id = 1""");
        addSql3IfSupportsDataModifyingCte("""
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.id > ?""", """
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.tenant_id = 1 AND c.id > ?""", """
                WITH changed AS (DELETE FROM items WHERE id = ? RETURNING id, tenant_id) SELECT c.id FROM changed \
                c WHERE c.id > ? AND c.tenant_id = 1""");
    }

    private void registerUsingJoinCases() {
        addSql3("SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1 AND a.tenant_id \
                = 1 AND b.tenant_id = 1""");
        addSql3("SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id, tenant_id) WHERE a.id = 1", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id, tenant_id) WHERE a.tenant_id = \
                1 AND b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id, tenant_id) WHERE a.id = 1 AND \
                a.tenant_id = 1 AND b.tenant_id = 1""");
        addSql3(
                "SELECT b.amount FROM accounts a JOIN details b USING (link_id) WHERE a.id = 1",
                "SELECT b.amount FROM accounts a JOIN details b USING (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND a.id = 1",
                "SELECT b.amount FROM accounts a JOIN details b USING (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1");
        addSql3("SELECT b.amount FROM accounts a JOIN details b USING (link_id, tenant_id) WHERE a.id = 1", """
                SELECT b.amount FROM accounts a JOIN details b USING (link_id, tenant_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT b.amount FROM accounts a JOIN details b USING (link_id, tenant_id) WHERE a.id = 1 AND \
                a.tenant_id = 1 AND b.tenant_id = 1""");
        addSql3(
                "SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c USING (link_id) WHERE a.id = 1",
                """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c USING \
                (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND a.id = 1""", """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c USING \
                (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1""");
        addSql3("""
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c ON \
                b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) INNER JOIN secrets c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1""");
        addSql3("""
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) LEFT JOIN secrets c ON \
                b.link_id = c.link_id AND c.id = 23 WHERE a.id = 1""", """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) LEFT JOIN secrets c ON \
                c.tenant_id = 1 AND b.link_id = c.link_id AND c.id = 23 WHERE a.tenant_id = 1 AND b.tenant_id = 1 \
                AND a.id = 1""", """
                SELECT c.amount FROM accounts a INNER JOIN details b USING (link_id) LEFT JOIN secrets c ON \
                b.link_id = c.link_id AND c.id = 23 AND c.tenant_id = 1 WHERE a.id = 1 AND a.tenant_id = 1 AND \
                b.tenant_id = 1""");
        addSql3("""
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) RIGHT JOIN secrets c ON \
                b.link_id = c.link_id ORDER BY c.id""", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) RIGHT JOIN secrets c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND b.link_id = c.link_id WHERE c.tenant_id = 1 ORDER BY c.id""", """
                SELECT b.amount FROM accounts a INNER JOIN details b USING (link_id) RIGHT JOIN secrets c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 WHERE c.tenant_id = 1 ORDER BY c.id""");
        addSql3("""
                SELECT c.amount FROM (accounts a INNER JOIN details b USING (link_id)) INNER JOIN secrets c ON \
                b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM (accounts a INNER JOIN details b USING (link_id)) INNER JOIN secrets c ON \
                a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 AND b.link_id = c.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM (accounts a INNER JOIN details b USING (link_id)) INNER JOIN secrets c ON \
                b.link_id = c.link_id AND a.tenant_id = 1 AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1""");
        addSql3("""
                SELECT c.amount FROM accounts a LEFT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                a.link_id = b.link_id WHERE a.id = 1""", """
                SELECT c.amount FROM accounts a LEFT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                b.tenant_id = 1 AND c.tenant_id = 1 AND a.link_id = b.link_id WHERE a.tenant_id = 1 AND a.id = 1""", """
                SELECT c.amount FROM accounts a LEFT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                a.link_id = b.link_id AND b.tenant_id = 1 AND c.tenant_id = 1 WHERE a.id = 1 AND a.tenant_id = 1""");
        addSql3("""
                SELECT c.amount FROM accounts a RIGHT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                a.link_id = b.link_id ORDER BY c.id""", """
                SELECT c.amount FROM accounts a RIGHT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                a.tenant_id = 1 AND a.link_id = b.link_id WHERE b.tenant_id = 1 AND c.tenant_id = 1 ORDER BY c.id""", """
                SELECT c.amount FROM accounts a RIGHT JOIN (details b INNER JOIN secrets c USING (link_id)) ON \
                a.link_id = b.link_id AND a.tenant_id = 1 WHERE b.tenant_id = 1 AND c.tenant_id = 1 ORDER BY c.id""");
        addSql3("SELECT b.amount FROM accounts a INNER JOIN details b ON a.link_id = b.link_id WHERE a.id = 1", """
                SELECT b.amount FROM accounts a INNER JOIN details b ON a.tenant_id = 1 AND b.tenant_id = 1 AND \
                a.link_id = b.link_id WHERE a.id = 1""", """
                SELECT b.amount FROM accounts a INNER JOIN details b ON a.link_id = b.link_id AND a.tenant_id = 1 \
                AND b.tenant_id = 1 WHERE a.id = 1""");
        addSql3(
                "SELECT * FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1",
                "SELECT * FROM accounts a INNER JOIN details b USING (link_id) WHERE a.tenant_id = 1 AND b.tenant_id = 1 AND a.id = 1",
                "SELECT * FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1 AND a.tenant_id = 1 AND b.tenant_id = 1");
        addSql3("SELECT link_id FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1", """
                SELECT link_id FROM accounts a INNER JOIN details b USING (link_id) WHERE a.tenant_id = 1 AND \
                b.tenant_id = 1 AND a.id = 1""", """
                SELECT link_id FROM accounts a INNER JOIN details b USING (link_id) WHERE a.id = 1 AND a.tenant_id = \
                1 AND b.tenant_id = 1""");
        addSql3(
                "SELECT b.amount FROM with_as_accounts a INNER JOIN details b USING (link_id) WHERE a.id = 3",
                "SELECT b.amount FROM with_as_accounts a INNER JOIN details b USING (link_id) WHERE b.tenant_id = 1 AND a.id = 3",
                "SELECT b.amount FROM with_as_accounts a INNER JOIN details b USING (link_id) WHERE a.id = 3 AND b.tenant_id = 1");

    }

    private void registerDmlSubqueryCases() {
        // UPDATE/DELETE WHERE subqueries must also be tenant scoped.
        addSql3("UPDATE accounts a SET balance = 77 WHERE a.id IN (SELECT s.account_id FROM secrets s)", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND a.id IN (SELECT s.account_id FROM \
                secrets s WHERE s.tenant_id = 1)""", """
                UPDATE accounts a SET balance = 77 WHERE a.id IN (SELECT s.account_id FROM secrets s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3(
                "DELETE FROM accounts a WHERE a.id IN (SELECT s.account_id FROM secrets s)",
                "DELETE FROM accounts a WHERE a.tenant_id = 1 AND a.id IN (SELECT s.account_id FROM secrets s WHERE s.tenant_id = 1)",
                "DELETE FROM accounts a WHERE a.id IN (SELECT s.account_id FROM secrets s WHERE s.tenant_id = 1) AND a.tenant_id = 1");
        addSql3("UPDATE accounts a SET balance = 77 WHERE a.id NOT IN (SELECT s.account_id FROM secrets s)", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND a.id NOT IN (SELECT s.account_id FROM \
                secrets s WHERE s.tenant_id = 1)""", """
                UPDATE accounts a SET balance = 77 WHERE a.id NOT IN (SELECT s.account_id FROM secrets s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3(
                "DELETE FROM accounts a WHERE a.id NOT IN (SELECT s.account_id FROM secrets s)",
                "DELETE FROM accounts a WHERE a.tenant_id = 1 AND a.id NOT IN (SELECT s.account_id FROM secrets s WHERE s.tenant_id = 1)",
                "DELETE FROM accounts a WHERE a.id NOT IN (SELECT s.account_id FROM secrets s WHERE s.tenant_id = 1) AND a.tenant_id = 1");
        addSql3("UPDATE accounts a SET balance = 77 WHERE EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id)", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND EXISTS (SELECT 1 FROM secrets s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id)""", """
                UPDATE accounts a SET balance = 77 WHERE EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id \
                AND s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3("DELETE FROM accounts a WHERE EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id)", """
                DELETE FROM accounts a WHERE a.tenant_id = 1 AND EXISTS (SELECT 1 FROM secrets s WHERE s.tenant_id = \
                1 AND s.account_id = a.id)""", """
                DELETE FROM accounts a WHERE EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3(
                "UPDATE accounts a SET balance = 77 WHERE NOT EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id)",
                """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND NOT EXISTS (SELECT 1 FROM secrets s \
                WHERE s.tenant_id = 1 AND s.account_id = a.id)""", """
                UPDATE accounts a SET balance = 77 WHERE NOT EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = \
                a.id AND s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3("DELETE FROM accounts a WHERE NOT EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id)", """
                DELETE FROM accounts a WHERE a.tenant_id = 1 AND NOT EXISTS (SELECT 1 FROM secrets s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id)""", """
                DELETE FROM accounts a WHERE NOT EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3("UPDATE accounts a SET balance = 77 WHERE a.id = (SELECT MIN(s.account_id) FROM secrets s)", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND a.id = (SELECT MIN(s.account_id) FROM \
                secrets s WHERE s.tenant_id = 1)""", """
                UPDATE accounts a SET balance = 77 WHERE a.id = (SELECT MIN(s.account_id) FROM secrets s WHERE \
                s.tenant_id = 1) AND a.tenant_id = 1""");
        addSql3(
                "DELETE FROM accounts a WHERE a.id = (SELECT MIN(s.account_id) FROM secrets s)",
                "DELETE FROM accounts a WHERE a.tenant_id = 1 AND a.id = (SELECT MIN(s.account_id) FROM secrets s WHERE s.tenant_id = 1)",
                "DELETE FROM accounts a WHERE a.id = (SELECT MIN(s.account_id) FROM secrets s WHERE s.tenant_id = 1) AND a.tenant_id = 1");
        addSql3("""
                UPDATE accounts a SET balance = 77 WHERE CASE WHEN EXISTS (SELECT 1 FROM secrets s WHERE \
                s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM secrets \
                s WHERE s.tenant_id = 1 AND s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                UPDATE accounts a SET balance = 77 WHERE CASE WHEN EXISTS (SELECT 1 FROM secrets s WHERE \
                s.account_id = a.id AND s.tenant_id = 1) THEN 1 ELSE 0 END = 1 AND a.tenant_id = 1""");
        addSql3(
                "DELETE FROM accounts a WHERE CASE WHEN EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id) THEN 1 ELSE 0 END = 1",
                """
                DELETE FROM accounts a WHERE a.tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM secrets s WHERE \
                s.tenant_id = 1 AND s.account_id = a.id) THEN 1 ELSE 0 END = 1""", """
                DELETE FROM accounts a WHERE CASE WHEN EXISTS (SELECT 1 FROM secrets s WHERE s.account_id = a.id AND \
                s.tenant_id = 1) THEN 1 ELSE 0 END = 1 AND a.tenant_id = 1""");
        addSql3(
                "UPDATE accounts a SET balance = 77 WHERE COALESCE((SELECT MIN(s.account_id) FROM secrets s), 0) = a.id",
                """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND COALESCE((SELECT MIN(s.account_id) FROM \
                secrets s WHERE s.tenant_id = 1), 0) = a.id""", """
                UPDATE accounts a SET balance = 77 WHERE COALESCE((SELECT MIN(s.account_id) FROM secrets s WHERE \
                s.tenant_id = 1), 0) = a.id AND a.tenant_id = 1""");
        addSql3("DELETE FROM accounts a WHERE COALESCE((SELECT MIN(s.account_id) FROM secrets s), 0) = a.id", """
                DELETE FROM accounts a WHERE a.tenant_id = 1 AND COALESCE((SELECT MIN(s.account_id) FROM secrets s \
                WHERE s.tenant_id = 1), 0) = a.id""", """
                DELETE FROM accounts a WHERE COALESCE((SELECT MIN(s.account_id) FROM secrets s WHERE s.tenant_id = \
                1), 0) = a.id AND a.tenant_id = 1""");
        addSql3("UPDATE accounts a SET balance = 77 WHERE (SELECT MIN(s.account_id) FROM secrets s) + 0 = a.id", """
                UPDATE accounts a SET balance = 77 WHERE a.tenant_id = 1 AND (SELECT MIN(s.account_id) FROM secrets \
                s WHERE s.tenant_id = 1) + 0 = a.id""", """
                UPDATE accounts a SET balance = 77 WHERE (SELECT MIN(s.account_id) FROM secrets s WHERE s.tenant_id \
                = 1) + 0 = a.id AND a.tenant_id = 1""");
        addSql3("DELETE FROM accounts a WHERE (SELECT MIN(s.account_id) FROM secrets s) + 0 = a.id", """
                DELETE FROM accounts a WHERE a.tenant_id = 1 AND (SELECT MIN(s.account_id) FROM secrets s WHERE \
                s.tenant_id = 1) + 0 = a.id""", """
                DELETE FROM accounts a WHERE (SELECT MIN(s.account_id) FROM secrets s WHERE s.tenant_id = 1) + 0 = \
                a.id AND a.tenant_id = 1""");
        addSql3(
                "UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s) WHERE id = 1",
                "UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) WHERE tenant_id = 1 AND id = 1",
                "UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) WHERE id = 1 AND tenant_id = 1");
        addSql3("UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s) + 0 WHERE id = 1", """
                UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) + 0 WHERE \
                tenant_id = 1 AND id = 1""", """
                UPDATE accounts SET balance = (SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) + 0 WHERE \
                id = 1 AND tenant_id = 1""");
        addSql3(
                "UPDATE accounts SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM secrets s) ELSE 0 END WHERE id = 1",
                """
                UPDATE accounts SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM secrets s WHERE \
                s.tenant_id = 1) ELSE 0 END WHERE tenant_id = 1 AND id = 1""", """
                UPDATE accounts SET balance = CASE WHEN id = 1 THEN (SELECT MAX(s.secret) FROM secrets s WHERE \
                s.tenant_id = 1) ELSE 0 END WHERE id = 1 AND tenant_id = 1""");
        addSql3("UPDATE accounts SET balance = CAST((SELECT MAX(s.secret) FROM secrets s) AS INTEGER) WHERE id = 1", """
                UPDATE accounts SET balance = CAST((SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) AS \
                INTEGER) WHERE tenant_id = 1 AND id = 1""", """
                UPDATE accounts SET balance = CAST((SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) AS \
                INTEGER) WHERE id = 1 AND tenant_id = 1""");
        addSql3("UPDATE accounts SET balance = COALESCE((SELECT MAX(s.secret) FROM secrets s) + 0, 0) WHERE id = 1", """
                UPDATE accounts SET balance = COALESCE((SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) + \
                0, 0) WHERE tenant_id = 1 AND id = 1""", """
                UPDATE accounts SET balance = COALESCE((SELECT MAX(s.secret) FROM secrets s WHERE s.tenant_id = 1) + \
                0, 0) WHERE id = 1 AND tenant_id = 1""");
        addSql3(
                "UPDATE accounts SET balance = 77 WHERE id IN (SELECT s.account_id FROM with_as_secrets s)",
                "UPDATE accounts SET balance = 77 WHERE tenant_id = 1 AND id IN (SELECT s.account_id FROM with_as_secrets s)",
                "UPDATE accounts SET balance = 77 WHERE id IN (SELECT s.account_id FROM with_as_secrets s) AND tenant_id = 1");
        addSql3(
                "DELETE FROM accounts WHERE id IN (SELECT s.account_id FROM with_as_secrets s)",
                "DELETE FROM accounts WHERE tenant_id = 1 AND id IN (SELECT s.account_id FROM with_as_secrets s)",
                "DELETE FROM accounts WHERE id IN (SELECT s.account_id FROM with_as_secrets s) AND tenant_id = 1");
        addSql2(
                "UPDATE with_as_accounts SET balance = 77 WHERE id IN (SELECT s.account_id FROM secrets s)",
                "UPDATE with_as_accounts SET balance = 77 WHERE id IN (SELECT s.account_id FROM secrets s)");
        addSql2(
                "DELETE FROM with_as_accounts WHERE id IN (SELECT s.account_id FROM secrets s)",
                "DELETE FROM with_as_accounts WHERE id IN (SELECT s.account_id FROM secrets s)");

    }

    private void registerInsertAndDmlCases() {
        addSql2("insert into entity (id) values (?)", "INSERT INTO entity (id, tenant_id) VALUES (?, 1)");
        addSql2(
                "insert into entity (id,name) values (?,?)",
                "INSERT INTO entity (id, name, tenant_id) VALUES (?, ?, 1)");
        // batch
        addSql2("insert into entity (id) values (?),(?)", "INSERT INTO entity (id, tenant_id) VALUES (?, 1), (?, 1)");
        addSql2(
                "insert into entity (id,name) values (?,?),(?,?)",
                "INSERT INTO entity (id, name, tenant_id) VALUES (?, ?, 1), (?, ?, 1)");
        // 无 insert的列
        addSql2("insert into entity value (?,?)", "INSERT INTO entity VALUES (?, ?)");
        // 自己加了insert的列
        addSql2(
                "insert into entity (id,name,tenant_id) value (?,?,?)",
                "INSERT INTO entity (id, name, tenant_id) VALUES (?, ?, ?)");
        // insert into select
        addSql2(
                "insert into entity (id,name) select id,name from entity2",
                "INSERT INTO entity (id, name, tenant_id) SELECT id, name, tenant_id FROM entity2 WHERE tenant_id = 1");
        addSql2(
                "insert into entity (id,name) select * from entity2 e2",
                "INSERT INTO entity (id, name, tenant_id) SELECT * FROM entity2 e2 WHERE e2.tenant_id = 1");
        addSql2("insert into entity (id,name) select id,name from (select id,name from entity3 e3) t", """
                INSERT INTO entity (id, name, tenant_id) SELECT id, name, tenant_id FROM (SELECT id, name, tenant_id \
                FROM entity3 e3 WHERE e3.tenant_id = 1) t""");
        addSql2("insert into entity (id,name) select * from (select id,name from entity3 e3) t", """
                INSERT INTO entity (id, name, tenant_id) SELECT * FROM (SELECT id, name, tenant_id FROM entity3 e3 \
                WHERE e3.tenant_id = 1) t""");
        addSql2("insert into entity (id,name) select t.* from (select id,name from entity3 e3) t", """
                INSERT INTO entity (id, name, tenant_id) SELECT t.* FROM (SELECT id, name, tenant_id FROM entity3 e3 \
                WHERE e3.tenant_id = 1) t""");

        addSql3(
                "delete from entity where id = ?", "DELETE FROM entity WHERE tenant_id = 1 AND id = ?",
                "DELETE FROM entity WHERE id = ? AND tenant_id = 1");

        addSql3(
                "update entity set name = ? where id = ?", "UPDATE entity SET name = ? WHERE tenant_id = 1 AND id = ?",
                "UPDATE entity SET name = ? WHERE id = ? AND tenant_id = 1");

        // set subSelect
        addSql3("UPDATE entity e SET e.cq = (SELECT e1.total FROM entity e1 WHERE e1.id = ?) WHERE e.id = ?", """
                UPDATE entity e SET e.cq = (SELECT e1.total FROM entity e1 WHERE e1.tenant_id = 1 AND e1.id = ?) \
                WHERE e.tenant_id = 1 AND e.id = ?""", """
                UPDATE entity e SET e.cq = (SELECT e1.total FROM entity e1 WHERE e1.id = ? AND e1.tenant_id = 1) \
                WHERE e.id = ? AND e.tenant_id = 1""");

        addSql2(
                "UPDATE sys_user SET (name, age) = ('秋秋', 18), address = 'test'",
                "UPDATE sys_user SET (name, age) = ('秋秋', 18), address = 'test' WHERE tenant_id = 1");

        addSql2(
                "UPDATE entity t1 INNER JOIN entity t2 ON t1.a= t2.a SET t1.b = t2.b, t1.c = t2.c",
                "UPDATE entity t1 INNER JOIN entity t2 ON t1.a = t2.a SET t1.b = t2.b, t1.c = t2.c WHERE t1.tenant_id = 1");

        addSql3("INSERT INTO items (id) SELECT s.val FROM items a JOIN rules s ON a.tenant_id = s.tenant_id", """
                INSERT INTO items (id, tenant_id) SELECT s.val, 1 FROM items a JOIN rules s ON s.tenant_id = 1 AND \
                a.tenant_id = s.tenant_id WHERE a.tenant_id = 1""", """
                INSERT INTO items (id, tenant_id) SELECT s.val, 1 FROM items a JOIN rules s ON a.tenant_id = \
                s.tenant_id AND s.tenant_id = 1 WHERE a.tenant_id = 1""");
    }

    private void registerSelectCases() {
        // 单表
        addSql3(
                "select * from entity where id = ?", "SELECT * FROM entity WHERE tenant_id = 1 AND id = ?",
                "SELECT * FROM entity WHERE id = ? AND tenant_id = 1");

        addSql3(
                "select * from entity where id = ? or name = ?",
                "SELECT * FROM entity WHERE tenant_id = 1 AND (id = ? OR name = ?)",
                "SELECT * FROM entity WHERE (id = ? OR name = ?) AND tenant_id = 1");

        addSql3(
                "SELECT * FROM entity WHERE (id = ? OR name = ?)",
                "SELECT * FROM entity WHERE tenant_id = 1 AND (id = ? OR name = ?)",
                "SELECT * FROM entity WHERE (id = ? OR name = ?) AND tenant_id = 1");

        /* not */
        addSql3(
                "SELECT * FROM entity WHERE not (id = ? OR name = ?)",
                "SELECT * FROM entity WHERE tenant_id = 1 AND NOT (id = ? OR name = ?)",
                "SELECT * FROM entity WHERE NOT (id = ? OR name = ?) AND tenant_id = 1");

        addSql3(
                "SELECT * FROM entity u WHERE not (u.id = ? OR u.name = ?)",
                "SELECT * FROM entity u WHERE u.tenant_id = 1 AND NOT (u.id = ? OR u.name = ?)",
                "SELECT * FROM entity u WHERE NOT (u.id = ? OR u.name = ?) AND u.tenant_id = 1");

        /* in */
        addSql3("SELECT * FROM entity e WHERE e.id IN (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id IN (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id IN (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");
        // 在最前
        addSql3("SELECT * FROM entity e WHERE e.id IN (select e1.id from entity1 e1 where e1.id = ?) and e.id = ?", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id IN (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?""", """
                SELECT * FROM entity e WHERE e.id IN (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.id = ? AND e.tenant_id = 1""");
        // 在最后
        addSql3("SELECT * FROM entity e WHERE e.id = ? and e.id IN (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id = ? AND e.id IN (SELECT e1.id FROM entity1 e1 \
                WHERE e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id = ? AND e.id IN (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.tenant_id = 1""");
        // 在中间
        addSql3(
                "SELECT * FROM entity e WHERE e.id = ? and e.id IN (select e1.id from entity1 e1 where e1.id = ?) and e.id = ?",
                """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id = ? AND e.id IN (SELECT e1.id FROM entity1 e1 \
                WHERE e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?""", """
                SELECT * FROM entity e WHERE e.id = ? AND e.id IN (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.id = ? AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e WHERE e.id = (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id = (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id = (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id = \
                1) AND e.tenant_id = 1""");

        /* inner not = */
        addSql3("SELECT * FROM entity e WHERE not (e.id = (select e1.id from entity1 e1 where e1.id = ?))", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND NOT (e.id = (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?))""", """
                SELECT * FROM entity e WHERE NOT (e.id = (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1)) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e WHERE not (e.id = (select e1.id from entity1 e1 where e1.id = ?) and e.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND NOT (e.id = (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?) AND e.id = ?)""", """
                SELECT * FROM entity e WHERE NOT (e.id = (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.id = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e WHERE EXISTS (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND EXISTS (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE EXISTS (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id = \
                1) AND e.tenant_id = 1""");

        addSql3(
                "SELECT EXISTS (SELECT 1 FROM entity1 e WHERE e.id = ? LIMIT 1)",
                "SELECT EXISTS (SELECT 1 FROM entity1 e WHERE e.tenant_id = 1 AND e.id = ? LIMIT 1)",
                "SELECT EXISTS (SELECT 1 FROM entity1 e WHERE e.id = ? AND e.tenant_id = 1 LIMIT 1)");

        /* NOT EXISTS */
        addSql3("SELECT * FROM entity e WHERE NOT EXISTS (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND NOT EXISTS (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE NOT EXISTS (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND \
                e1.tenant_id = 1) AND e.tenant_id = 1""");

        /* >= */
        addSql3("SELECT * FROM entity e WHERE e.id >= (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id >= (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id >= (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        /* <= */
        addSql3("SELECT * FROM entity e WHERE e.id <= (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id <= (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id <= (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        /* <> */
        addSql3("SELECT * FROM entity e WHERE e.id <> (select e1.id from entity1 e1 where e1.id = ?)", """
                SELECT * FROM entity e WHERE e.tenant_id = 1 AND e.id <> (SELECT e1.id FROM entity1 e1 WHERE \
                e1.tenant_id = 1 AND e1.id = ?)""", """
                SELECT * FROM entity e WHERE e.id <> (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? AND e1.tenant_id \
                = 1) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM (select e.id from entity e WHERE e.id = (select e1.id from entity1 e1 where e1.id = ?))", """
                SELECT * FROM (SELECT e.id FROM entity e WHERE e.tenant_id = 1 AND e.id = (SELECT e1.id FROM entity1 \
                e1 WHERE e1.tenant_id = 1 AND e1.id = ?))""", """
                SELECT * FROM (SELECT e.id FROM entity e WHERE e.id = (SELECT e1.id FROM entity1 e1 WHERE e1.id = ? \
                AND e1.tenant_id = 1) AND e.tenant_id = 1)""");

        addSql3("select t1.col1,(select t2.col2 from t2 t2 where t1.col1=t2.col1) from t1 t1", """
                SELECT t1.col1, (SELECT t2.col2 FROM t2 t2 WHERE t2.tenant_id = 1 AND t1.col1 = t2.col1) FROM t1 t1 \
                WHERE t1.tenant_id = 1""", """
                SELECT t1.col1, (SELECT t2.col2 FROM t2 t2 WHERE t1.col1 = t2.col1 AND t2.tenant_id = 1) FROM t1 t1 \
                WHERE t1.tenant_id = 1""");

        addSql3("""
                SELECT e1.*, IF((SELECT e2.id FROM entity2 e2 WHERE e2.id = 1) = 1, e2.type, e1.type) AS type FROM \
                entity e1 WHERE e1.id = ?""", """
                SELECT e1.*, IF((SELECT e2.id FROM entity2 e2 WHERE e2.tenant_id = 1 AND e2.id = 1) = 1, e2.type, \
                e1.type) AS type FROM entity e1 WHERE e1.tenant_id = 1 AND e1.id = ?""", """
                SELECT e1.*, IF((SELECT e2.id FROM entity2 e2 WHERE e2.id = 1 AND e2.tenant_id = 1) = 1, e2.type, \
                e1.type) AS type FROM entity e1 WHERE e1.id = ? AND e1.tenant_id = 1""");

        addSql3("SELECT id FROM items GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE tenant_id = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE \
                tenant_id = 1 AND val > 0)""", """
                SELECT id FROM items WHERE tenant_id = 1 GROUP BY id HAVING EXISTS (SELECT 1 FROM rules WHERE val \
                > 0 AND tenant_id = 1)""");
        addSql2("SELECT id FROM items ORDER BY ABS(id - (SELECT val FROM rules))", """
                SELECT id FROM items WHERE tenant_id = 1 ORDER BY ABS(id - (SELECT val FROM rules WHERE tenant_id \
                = 1))""");
    }

    private void registerProjectionSubqueryCases() {
        addSql3(
                "SELECT (SELECT val FROM rules) FROM items WHERE id = 1",
                "SELECT (SELECT val FROM rules WHERE tenant_id = 1) FROM items WHERE tenant_id = 1 AND id = 1",
                "SELECT (SELECT val FROM rules WHERE tenant_id = 1) FROM items WHERE id = 1 AND tenant_id = 1");
        addSql3(
                "SELECT (SELECT val FROM rules) + 0 FROM items WHERE id = 1",
                "SELECT (SELECT val FROM rules WHERE tenant_id = 1) + 0 FROM items WHERE tenant_id = 1 AND id = 1",
                "SELECT (SELECT val FROM rules WHERE tenant_id = 1) + 0 FROM items WHERE id = 1 AND tenant_id = 1");
        addSql3("SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules) ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE tenant_id = 1) ELSE 0 END FROM items \
                WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE tenant_id = 1) ELSE 0 END FROM items \
                WHERE id = 1 AND tenant_id = 1""");
        addSql3("SELECT CASE WHEN (SELECT val FROM rules) > 0 THEN 1 ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN (SELECT val FROM rules WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 END FROM items \
                WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN (SELECT val FROM rules WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 END FROM items \
                WHERE id = 1 AND tenant_id = 1""");
        addSql3("SELECT CAST((SELECT val FROM rules) AS INTEGER) FROM items WHERE id = 1", """
                SELECT CAST((SELECT val FROM rules WHERE tenant_id = 1) AS INTEGER) FROM items WHERE tenant_id = 1 \
                AND id = 1""", """
                SELECT CAST((SELECT val FROM rules WHERE tenant_id = 1) AS INTEGER) FROM items WHERE id = 1 AND \
                tenant_id = 1""");
        addSql3("SELECT COALESCE((SELECT val FROM rules) + 0, 0) FROM items WHERE id = 1", """
                SELECT COALESCE((SELECT val FROM rules WHERE tenant_id = 1) + 0, 0) FROM items WHERE tenant_id = 1 \
                AND id = 1""", """
                SELECT COALESCE((SELECT val FROM rules WHERE tenant_id = 1) + 0, 0) FROM items WHERE id = 1 AND \
                tenant_id = 1""");
        addSql3("SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules) ELSE 0 END) FROM items WHERE id = 1", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE tenant_id = 1) ELSE 0 END) FROM \
                items WHERE tenant_id = 1 AND id = 1""", """
                SELECT ABS(CASE WHEN id = 1 THEN (SELECT val FROM rules WHERE tenant_id = 1) ELSE 0 END) FROM \
                items WHERE id = 1 AND tenant_id = 1""");
        addSql3(
                "SELECT -(-(SELECT val FROM rules)) FROM items WHERE id = 1",
                "SELECT -(-(SELECT val FROM rules WHERE tenant_id = 1)) FROM items WHERE tenant_id = 1 AND id = 1",
                "SELECT -(-(SELECT val FROM rules WHERE tenant_id = 1)) FROM items WHERE id = 1 AND tenant_id = 1");
        addSql3("SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0) THEN 1 ELSE 0 END FROM items WHERE id = 1", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE tenant_id = 1 AND val > 0) THEN 1 ELSE 0 END \
                FROM items WHERE tenant_id = 1 AND id = 1""", """
                SELECT CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0 AND tenant_id = 1) THEN 1 ELSE 0 END \
                FROM items WHERE id = 1 AND tenant_id = 1""");
        addSql3(
                "SELECT ABS((SELECT val FROM with_as_rules) + 0) FROM items WHERE id = 1",
                "SELECT ABS((SELECT val FROM with_as_rules) + 0) FROM items WHERE tenant_id = 1 AND id = 1",
                "SELECT ABS((SELECT val FROM with_as_rules) + 0) FROM items WHERE id = 1 AND tenant_id = 1");
    }

    private void registerPredicateSubqueryCases() {
        addSql3("SELECT id FROM items WHERE COALESCE((SELECT val FROM rules), 0) > 0", """
                SELECT id FROM items WHERE tenant_id = 1 AND COALESCE((SELECT val FROM rules WHERE tenant_id = 1), \
                0) > 0""", """
                SELECT id FROM items WHERE COALESCE((SELECT val FROM rules WHERE tenant_id = 1), 0) > 0 AND \
                tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE CAST((SELECT val FROM rules) AS INTEGER) > 0", """
                SELECT id FROM items WHERE tenant_id = 1 AND CAST((SELECT val FROM rules WHERE tenant_id = 1) AS \
                INTEGER) > 0""", """
                SELECT id FROM items WHERE CAST((SELECT val FROM rules WHERE tenant_id = 1) AS INTEGER) > 0 AND \
                tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE CASE WHEN (SELECT val FROM rules) > 0 THEN 1 ELSE 0 END = 1", """
                SELECT id FROM items WHERE tenant_id = 1 AND CASE WHEN (SELECT val FROM rules WHERE tenant_id = 1) \
                > 0 THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM items WHERE CASE WHEN (SELECT val FROM rules WHERE tenant_id = 1) > 0 THEN 1 ELSE 0 \
                END = 1 AND tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE (SELECT val FROM rules) BETWEEN 1 AND 2", """
                SELECT id FROM items WHERE tenant_id = 1 AND (SELECT val FROM rules WHERE tenant_id = 1) BETWEEN 1 \
                AND 2""", """
                SELECT id FROM items WHERE (SELECT val FROM rules WHERE tenant_id = 1) BETWEEN 1 AND 2 AND \
                tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE 1 BETWEEN 0 AND (SELECT val FROM rules)", """
                SELECT id FROM items WHERE tenant_id = 1 AND 1 BETWEEN 0 AND (SELECT val FROM rules WHERE \
                tenant_id = 1)""", """
                SELECT id FROM items WHERE 1 BETWEEN 0 AND (SELECT val FROM rules WHERE tenant_id = 1) AND \
                tenant_id = 1""");
        addSql3(
                "SELECT id FROM items WHERE (SELECT val FROM rules) IN (1, 2)",
                "SELECT id FROM items WHERE tenant_id = 1 AND (SELECT val FROM rules WHERE tenant_id = 1) IN (1, 2)",
                "SELECT id FROM items WHERE (SELECT val FROM rules WHERE tenant_id = 1) IN (1, 2) AND tenant_id = 1");
        addSql3(
                "SELECT id FROM items WHERE 1 IN ((SELECT val FROM rules), 2)",
                "SELECT id FROM items WHERE tenant_id = 1 AND 1 IN ((SELECT val FROM rules WHERE tenant_id = 1), 2)",
                "SELECT id FROM items WHERE 1 IN ((SELECT val FROM rules WHERE tenant_id = 1), 2) AND tenant_id = 1");
        addSql3(
                "SELECT id FROM items WHERE (SELECT val FROM rules) > 0",
                "SELECT id FROM items WHERE tenant_id = 1 AND (SELECT val FROM rules WHERE tenant_id = 1) > 0",
                "SELECT id FROM items WHERE (SELECT val FROM rules WHERE tenant_id = 1) > 0 AND tenant_id = 1");
        addSql3("SELECT id FROM items WHERE (SELECT val FROM rules WHERE val > 0) IS NOT NULL", """
                SELECT id FROM items WHERE tenant_id = 1 AND (SELECT val FROM rules WHERE tenant_id = 1 AND val > \
                0) IS NOT NULL""", """
                SELECT id FROM items WHERE (SELECT val FROM rules WHERE val > 0 AND tenant_id = 1) IS NOT NULL AND \
                tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE id IN (SELECT tenant_id FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE tenant_id = 1 AND id IN (SELECT tenant_id FROM rules WHERE tenant_id = \
                1 AND val > 0)""", """
                SELECT id FROM items WHERE id IN (SELECT tenant_id FROM rules WHERE val > 0 AND tenant_id = 1) AND \
                tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0) THEN 1 ELSE 0 END = 1", """
                SELECT id FROM items WHERE tenant_id = 1 AND CASE WHEN EXISTS (SELECT 1 FROM rules WHERE tenant_id \
                = 1 AND val > 0) THEN 1 ELSE 0 END = 1""", """
                SELECT id FROM items WHERE CASE WHEN EXISTS (SELECT 1 FROM rules WHERE val > 0 AND tenant_id = 1) \
                THEN 1 ELSE 0 END = 1 AND tenant_id = 1""");
        addSql3("SELECT id FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0)", """
                SELECT id FROM items WHERE tenant_id = 1 AND EXISTS (SELECT 1 FROM rules WHERE tenant_id = 1 AND \
                val > 0)""", """
                SELECT id FROM items WHERE EXISTS (SELECT 1 FROM rules WHERE val > 0 AND tenant_id = 1) AND \
                tenant_id = 1""");
    }

    private void registerJoinCases() {
        // left join
        addSql3("SELECT * FROM entity e left join entity1 e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = \
                1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e left join entity1 e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = \
                1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e left join entity1 e1 on e1.id = e.id left join entity2 e2 on e1.id = e2.id", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id LEFT JOIN entity2 \
                e2 ON e2.tenant_id = 1 AND e1.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 LEFT JOIN entity2 \
                e2 ON e1.id = e2.id AND e2.tenant_id = 1 WHERE e.tenant_id = 1""");

        // right join
        addSql3(
                "SELECT * FROM entity e right join entity1 e1 on e1.id = e.id",
                "SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e.tenant_id = 1 AND e1.id = e.id WHERE e1.tenant_id = 1",
                "SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 WHERE e1.tenant_id = 1");

        addSql2(
                "SELECT * FROM with_as_1 e right join entity1 e1 on e1.id = e.id",
                "SELECT * FROM with_as_1 e RIGHT JOIN entity1 e1 ON e1.id = e.id WHERE e1.tenant_id = 1");

        addSql3("SELECT * FROM entity e right join entity1 e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e.tenant_id = 1 AND e1.id = e.id WHERE e1.tenant_id \
                = 1 AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e1.tenant_id = 1""");

        addSql3("SELECT * FROM entity e right join entity1 e1 on e1.id = e.id right join entity2 e2 on e1.id = e2.id ", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e.tenant_id = 1 AND e1.id = e.id RIGHT JOIN entity2 \
                e2 ON e1.tenant_id = 1 AND e1.id = e2.id WHERE e2.tenant_id = 1""", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 RIGHT JOIN entity2 \
                e2 ON e1.id = e2.id AND e1.tenant_id = 1 WHERE e2.tenant_id = 1""");

        addSql3("SELECT * FROM entity e right join entity1 e1 on e1.id = e.id left join entity2 e2 on e1.id = e2.id", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e.tenant_id = 1 AND e1.id = e.id LEFT JOIN entity2 \
                e2 ON e2.tenant_id = 1 AND e1.id = e2.id WHERE e1.tenant_id = 1""", """
                SELECT * FROM entity e RIGHT JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 LEFT JOIN entity2 \
                e2 ON e1.id = e2.id AND e2.tenant_id = 1 WHERE e1.tenant_id = 1""");

        addSql3("SELECT * FROM entity e left join entity1 e1 on e1.id = e.id right join entity2 e2 on e1.id = e2.id", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id RIGHT JOIN entity2 \
                e2 ON e.tenant_id = 1 AND e1.id = e2.id WHERE e2.tenant_id = 1""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 RIGHT JOIN entity2 \
                e2 ON e1.id = e2.id AND e.tenant_id = 1 WHERE e2.tenant_id = 1""");

        addSql3("SELECT * FROM entity e left join entity1 e1 on e1.id = e.id inner join entity2 e2 on e1.id = e2.id", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id INNER JOIN entity2 \
                e2 ON e.tenant_id = 1 AND e2.tenant_id = 1 AND e1.id = e2.id""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 INNER JOIN entity2 \
                e2 ON e1.id = e2.id AND e.tenant_id = 1 AND e2.tenant_id = 1""");

        addSql3("select * from (select * from entity e) e1 left join entity2 e2 on e1.id = e2.id", """
                SELECT * FROM (SELECT * FROM entity e WHERE e.tenant_id = 1) e1 LEFT JOIN entity2 e2 ON e2.tenant_id \
                = 1 AND e1.id = e2.id""", """
                SELECT * FROM (SELECT * FROM entity e WHERE e.tenant_id = 1) e1 LEFT JOIN entity2 e2 ON e1.id = \
                e2.id AND e2.tenant_id = 1""");

        addSql2("select * from entity1 e1 left join (select * from entity2 e2) e22 on e1.id = e22.id", """
                SELECT * FROM entity1 e1 LEFT JOIN (SELECT * FROM entity2 e2 WHERE e2.tenant_id = 1) e22 ON e1.id = \
                e22.id WHERE e1.tenant_id = 1""");

        addSql3(
                "select * FROM (entity1 e1 right JOIN entity2 e2 ON e1.id = e2.id)",
                "SELECT * FROM (entity1 e1 RIGHT JOIN entity2 e2 ON e1.tenant_id = 1 AND e1.id = e2.id) WHERE e2.tenant_id = 1",
                "SELECT * FROM (entity1 e1 RIGHT JOIN entity2 e2 ON e1.id = e2.id AND e1.tenant_id = 1) WHERE e2.tenant_id = 1");

        addSql3(
                "select * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id)",
                "SELECT * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e2.tenant_id = 1 AND e1.id = e2.id) WHERE e1.tenant_id = 1",
                "SELECT * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id AND e2.tenant_id = 1) WHERE e1.tenant_id = 1");

        addSql3(
                "select * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id) right join entity3 e3 on e1.id = e3.id",
                """
                SELECT * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e2.tenant_id = 1 AND e1.id = e2.id) RIGHT JOIN \
                entity3 e3 ON e1.tenant_id = 1 AND e1.id = e3.id WHERE e3.tenant_id = 1""", """
                SELECT * FROM (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id AND e2.tenant_id = 1) RIGHT JOIN \
                entity3 e3 ON e1.id = e3.id AND e1.tenant_id = 1 WHERE e3.tenant_id = 1""");

        addSql3("select * FROM entity e LEFT JOIN (entity1 e1 right join entity2 e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM entity e LEFT JOIN (entity1 e1 RIGHT JOIN entity2 e2 ON e1.tenant_id = 1 AND e1.id = \
                e2.id) ON e2.tenant_id = 1 AND e.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM entity e LEFT JOIN (entity1 e1 RIGHT JOIN entity2 e2 ON e1.id = e2.id AND e1.tenant_id \
                = 1) ON e.id = e2.id AND e2.tenant_id = 1 WHERE e.tenant_id = 1""");

        addSql3("select * FROM entity e LEFT JOIN (entity1 e1 left join entity2 e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM entity e LEFT JOIN (entity1 e1 LEFT JOIN entity2 e2 ON e2.tenant_id = 1 AND e1.id = \
                e2.id) ON e1.tenant_id = 1 AND e.id = e2.id WHERE e.tenant_id = 1""", """
                SELECT * FROM entity e LEFT JOIN (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id AND e2.tenant_id \
                = 1) ON e.id = e2.id AND e1.tenant_id = 1 WHERE e.tenant_id = 1""");

        addSql3("select * FROM entity e RIGHT JOIN (entity1 e1 left join entity2 e2 ON e1.id = e2.id) on e.id = e2.id", """
                SELECT * FROM entity e RIGHT JOIN (entity1 e1 LEFT JOIN entity2 e2 ON e2.tenant_id = 1 AND e1.id = \
                e2.id) ON e.tenant_id = 1 AND e.id = e2.id WHERE e1.tenant_id = 1""", """
                SELECT * FROM entity e RIGHT JOIN (entity1 e1 LEFT JOIN entity2 e2 ON e1.id = e2.id AND e2.tenant_id \
                = 1) ON e.id = e2.id AND e.tenant_id = 1 WHERE e1.tenant_id = 1""");

        // 多个 on 尾缀的
        addSql3("""
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN entity2 e2 ON e2.id = e1.id ON e1.id = e.id \
                WHERE (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN entity2 e2 ON e2.tenant_id = 1 AND e2.id = \
                e1.id ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 AND (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN entity2 e2 ON e2.id = e1.id AND e2.tenant_id = \
                1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR e.NAME = ?) AND e.tenant_id = 1""");

        addSql3("""
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN with_as_A e2 ON e2.id = e1.id ON e1.id = e.id \
                WHERE (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN with_as_A e2 ON e2.id = e1.id ON e1.tenant_id \
                = 1 AND e1.id = e.id WHERE e.tenant_id = 1 AND (e.id = ? OR e.NAME = ?)""", """
                SELECT * FROM entity e LEFT JOIN entity1 e1 LEFT JOIN with_as_A e2 ON e2.id = e1.id ON e1.id = e.id \
                AND e1.tenant_id = 1 WHERE (e.id = ? OR e.NAME = ?) AND e.tenant_id = 1""");

        // inner join
        addSql3("SELECT * FROM entity e inner join entity1 e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM entity e INNER JOIN entity1 e1 ON e.tenant_id = 1 AND e1.tenant_id = 1 AND e1.id = \
                e.id WHERE e.id = ? OR e.name = ?""", """
                SELECT * FROM entity e INNER JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 AND e1.tenant_id = \
                1 WHERE e.id = ? OR e.name = ?""");

        addSql3("SELECT * FROM entity e inner join entity1 e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM entity e INNER JOIN entity1 e1 ON e.tenant_id = 1 AND e1.tenant_id = 1 AND e1.id = \
                e.id WHERE (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e INNER JOIN entity1 e1 ON e1.id = e.id AND e.tenant_id = 1 AND e1.tenant_id = \
                1 WHERE (e.id = ? OR e.name = ?)""");

        // ignore table
        addSql3(
                "SELECT * FROM entity e inner join with_as_1 w1 on w1.id = e.id WHERE (e.id = ? OR e.name = ?)",
                "SELECT * FROM entity e INNER JOIN with_as_1 w1 ON e.tenant_id = 1 AND w1.id = e.id WHERE (e.id = ? OR e.name = ?)",
                "SELECT * FROM entity e INNER JOIN with_as_1 w1 ON w1.id = e.id AND e.tenant_id = 1 WHERE (e.id = ? OR e.name = ?)");

        // 隐式内连接
        addSql3(
                "SELECT * FROM entity e,entity1 e1 WHERE e.id = e1.id",
                "SELECT * FROM entity e, entity1 e1 WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM entity e, entity1 e1 WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        // 隐式内连接
        addSql3(
                "SELECT * FROM entity a, with_as_entity1 b WHERE a.id = b.id",
                "SELECT * FROM entity a, with_as_entity1 b WHERE a.tenant_id = 1 AND a.id = b.id",
                "SELECT * FROM entity a, with_as_entity1 b WHERE a.id = b.id AND a.tenant_id = 1");

        addSql2(
                "SELECT * FROM with_as_entity a, with_as_entity1 b WHERE a.id = b.id",
                "SELECT * FROM with_as_entity a, with_as_entity1 b WHERE a.id = b.id");

        // SubJoin with 隐式内连接
        addSql3(
                "SELECT * FROM (entity e,entity1 e1) WHERE e.id = e1.id",
                "SELECT * FROM (entity e, entity1 e1) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM (entity e, entity1 e1) WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        addSql3("SELECT * FROM ((entity e,entity1 e1),entity2 e2) WHERE e.id = e1.id and e.id = e2.id", """
                SELECT * FROM ((entity e, entity1 e1), entity2 e2) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND \
                e2.tenant_id = 1 AND e.id = e1.id AND e.id = e2.id""", """
                SELECT * FROM ((entity e, entity1 e1), entity2 e2) WHERE e.id = e1.id AND e.id = e2.id AND \
                e.tenant_id = 1 AND e1.tenant_id = 1 AND e2.tenant_id = 1""");

        addSql3("SELECT * FROM (entity e,(entity1 e1,entity2 e2)) WHERE e.id = e1.id and e.id = e2.id", """
                SELECT * FROM (entity e, (entity1 e1, entity2 e2)) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND \
                e2.tenant_id = 1 AND e.id = e1.id AND e.id = e2.id""", """
                SELECT * FROM (entity e, (entity1 e1, entity2 e2)) WHERE e.id = e1.id AND e.id = e2.id AND \
                e.tenant_id = 1 AND e1.tenant_id = 1 AND e2.tenant_id = 1""");

        // 沙雕的括号写法
        addSql3(
                "SELECT * FROM (((entity e,entity1 e1))) WHERE e.id = e1.id",
                "SELECT * FROM (((entity e, entity1 e1))) WHERE e.tenant_id = 1 AND e1.tenant_id = 1 AND e.id = e1.id",
                "SELECT * FROM (((entity e, entity1 e1))) WHERE e.id = e1.id AND e.tenant_id = 1 AND e1.tenant_id = 1");

        // join
        addSql3("SELECT * FROM entity e join entity1 e1 on e1.id = e.id WHERE e.id = ? OR e.name = ?", """
                SELECT * FROM entity e JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 \
                AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT * FROM entity e join entity1 e1 on e1.id = e.id WHERE (e.id = ? OR e.name = ?)", """
                SELECT * FROM entity e JOIN entity1 e1 ON e1.tenant_id = 1 AND e1.id = e.id WHERE e.tenant_id = 1 \
                AND (e.id = ? OR e.name = ?)""", """
                SELECT * FROM entity e JOIN entity1 e1 ON e1.id = e.id AND e1.tenant_id = 1 WHERE (e.id = ? OR \
                e.name = ?) AND e.tenant_id = 1""");

        addSql3("SELECT a.id FROM items a LEFT JOIN rules s ON s.val = (SELECT val FROM rules)", """
                SELECT a.id FROM items a LEFT JOIN rules s ON s.tenant_id = 1 AND s.val = (SELECT val FROM rules \
                WHERE tenant_id = 1) WHERE a.tenant_id = 1""", """
                SELECT a.id FROM items a LEFT JOIN rules s ON s.val = (SELECT val FROM rules WHERE tenant_id = 1) \
                AND s.tenant_id = 1 WHERE a.tenant_id = 1""");
    }

    private void registerWithAndDuplicateKeyCases() {
        addSql2(
                "with with_as_A as (select * from entity) select * from with_as_A",
                "WITH with_as_A AS (SELECT * FROM entity WHERE tenant_id = 1) SELECT * FROM with_as_A");

        addSql2("INSERT INTO entity (name,age) VALUES ('秋秋',18),('秋秋','22') ON DUPLICATE KEY UPDATE age=18", """
                INSERT INTO entity (name, age, tenant_id) VALUES ('秋秋', 18, 1), ('秋秋', '22', 1) ON DUPLICATE KEY \
                UPDATE age = 18, tenant_id = 1""");
        addSql2("SELECT id FROM (WITH q AS (SELECT id, tenant_id FROM items s) SELECT id FROM q) t", """
                SELECT id FROM (WITH q AS (SELECT id, tenant_id FROM items s WHERE s.tenant_id = 1) SELECT id FROM \
                q WHERE tenant_id = 1) t""");
        addSql3("SELECT id FROM items WHERE id IN (WITH q AS (SELECT id, tenant_id FROM items s) SELECT id FROM q)", """
                SELECT id FROM items WHERE tenant_id = 1 AND id IN (WITH q AS (SELECT id, tenant_id FROM items s \
                WHERE s.tenant_id = 1) SELECT id FROM q WHERE tenant_id = 1)""", """
                SELECT id FROM items WHERE id IN (WITH q AS (SELECT id, tenant_id FROM items s WHERE s.tenant_id = \
                1) SELECT id FROM q WHERE tenant_id = 1) AND tenant_id = 1""");
        addSql2("(WITH q AS (SELECT id, tenant_id FROM items s) SELECT id FROM q)", """
                (WITH q AS (SELECT id, tenant_id FROM items s WHERE s.tenant_id = 1) SELECT id FROM q WHERE \
                tenant_id = 1)""");
        addSql2("WITH r AS (WITH q AS (SELECT id, tenant_id FROM items s) SELECT * FROM q) SELECT id FROM r", """
                WITH r AS (WITH q AS (SELECT id, tenant_id FROM items s WHERE s.tenant_id = 1) SELECT * FROM q \
                WHERE tenant_id = 1) SELECT id FROM r WHERE tenant_id = 1""");
        addSql2("(WITH q AS (SELECT id, tenant_id FROM items s) SELECT id FROM q UNION SELECT 1)", """
                (WITH q AS (SELECT id, tenant_id FROM items s WHERE s.tenant_id = 1) SELECT id FROM q WHERE \
                tenant_id = 1 UNION SELECT 1)""");
    }

    private void registerXorCases() {
        // XOR 的优先级低于 AND，追加租户条件时需要为原条件加括号。
        addSql3(
                "SELECT id FROM records WHERE 1 XOR 0", "SELECT id FROM records WHERE tenant_id = 1 AND (1 XOR 0)",
                "SELECT id FROM records WHERE (1 XOR 0) AND tenant_id = 1");
        addSql3(
                "SELECT id FROM records WHERE status = 1 XOR archived = 1",
                "SELECT id FROM records WHERE tenant_id = 1 AND (status = 1 XOR archived = 1)",
                "SELECT id FROM records WHERE (status = 1 XOR archived = 1) AND tenant_id = 1");
        addSql3(
                "UPDATE records SET status = 2 WHERE 1 XOR 0",
                "UPDATE records SET status = 2 WHERE tenant_id = 1 AND (1 XOR 0)",
                "UPDATE records SET status = 2 WHERE (1 XOR 0) AND tenant_id = 1");
        addSql3(
                "DELETE FROM records WHERE 1 XOR 0", "DELETE FROM records WHERE tenant_id = 1 AND (1 XOR 0)",
                "DELETE FROM records WHERE (1 XOR 0) AND tenant_id = 1");
        addSql3(
                "SELECT id FROM records WHERE (1 XOR 0)", "SELECT id FROM records WHERE tenant_id = 1 AND (1 XOR 0)",
                "SELECT id FROM records WHERE (1 XOR 0) AND tenant_id = 1");
        addSql3(
                "SELECT id FROM records WHERE id = 1 OR name = 'a'",
                "SELECT id FROM records WHERE tenant_id = 1 AND (id = 1 OR name = 'a')",
                "SELECT id FROM records WHERE (id = 1 OR name = 'a') AND tenant_id = 1");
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
                return tableName.startsWith("with_as");
            }
        });
    }

}

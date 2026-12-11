package com.baomidou.mybatisplus.test.extension.plugins.inner;

import org.junit.jupiter.api.Tag;

/**
 * {@code IllegalSQLInnerInterceptor} 对 SELECT 的拦截规则：where 必填、禁用 or 与 !=、 必须命中索引，JOIN 的左右表分别校验。
 *
 * @author miemie
 * @since 2022-04-11
 */
@Tag("unit")
class IllegalSqlSelectTest extends IllegalSqlTestSupport {

    IllegalSqlSelectTest() {
        registerWhereCases();
        registerIndexCases();
        registerSubqueryCases();
        registerJoinCases();
        registerDerivedTableCases();
    }

    private void registerWhereCases() {
        addRejectSql("select * from item");
        addRejectSql("select * from item where a != 1");

        addRejectSql("select * from item where a = 1 or b = 2");
        addRejectSql("select * from item where (a = 1 or b = 2)");

        addAcceptSql("select * from item where a = 1", connection());
    }

    private void registerIndexCases() {
        addAcceptSql("select * from item where a = 1 and b = 2", connection());
        // 反引号不影响列名识别
        addAcceptSql("select * from `item` where `a` = 1 and `b` = 2", connection());
        addAcceptSql("select * from `item` where a = 1 and `b` = 2", connection());

        // 联合索引只认最左列，c 上没有索引
        addRejectSql("select * from item where b = 2", connection());
        addRejectSql("select * from item where c = 3", connection());
        addRejectSql("select * from `item` where c = 3", connection());

        addAcceptSql("select * from item where a in (1, 3, 2)", connection());
        addAcceptSql("select * from item where a in (1, 3, 2) AND b = 2", connection());
        addRejectSql("select * from item where a in (1, 3, 2) or b = 2", connection());

        // 单表下 where 右侧的 or 不参与校验，括号包裹后整体算 or
        addAcceptSql("select * from item where a = 3 AND (c = 3 OR b = 2)", connection());
        addRejectSql("select * from item where (c = 3 OR b = 2)", connection());
        addRejectSql("select * from item where c = 3 OR b = 2", connection());
        addRejectSql("select * from item where (a = 3 AND c = 3 OR b = 2)", connection());
        addAcceptSql("select * from item where (a = 3 AND c = 3 AND b = 2)", connection());
    }

    private void registerSubqueryCases() {
        addRejectSql("select * from item where a != (SELECT b FROM `order` limit 1)");
        addAcceptSql("select * from item where a = (SELECT b FROM `order` limit 1)", connection());
        addAcceptSql("select * from item where a >= (SELECT b FROM `order` limit 1)", connection());
        addAcceptSql("select * from item where a <= (SELECT b FROM `order` limit 1)", connection());

        addRejectSql("select * from item where b = (SELECT b FROM `order` limit 1)", connection());
        addRejectSql("select * from item where b >= (SELECT b FROM `order` limit 1)", connection());
        addRejectSql("select * from item where b <= (SELECT b FROM `order` limit 1)", connection());
    }

    private void registerJoinCases() {
        addAcceptSql("SELECT * FROM item a INNER JOIN `order` b ON a.a = b.a WHERE a.a = 1", connection());
        addRejectSql("SELECT * FROM item a INNER JOIN `order` b ON a.a = b.a WHERE a.b = 1", connection());

        addAcceptSql("SELECT * FROM `item` a LEFT JOIN `order` b ON a.a = b.a WHERE a.a = 1", connection());
        addRejectSql("SELECT * FROM `item` a LEFT JOIN `order` b ON a.a = b.a WHERE a.b = 1", connection());

        // JOIN 右侧表读不到索引元数据
        addRejectSql("SELECT * FROM item a INNER JOIN other.item b ON a.a = b.a WHERE a.a = 3", connection());

        addAcceptSql(
                "select * from item a INNER JOIN `order` b ON a.a = b.a where a.a = 3 AND (b.c = 3 OR b.b = 2)",
                connection());
    }

    private void registerDerivedTableCases() {
        addAcceptSql("select count(*) from (select * from item where a = 1 and `b` = 2) t", connection());
        addAcceptSql(
                "select count(*) from (select count(*) from (select * from item where a = 1 and `b` = 2) t) c",
                connection());

        addRejectSql("select count(*) from (select * from item) t", connection());
        addRejectSql(
                "select count(*) from (select * from item where b = (SELECT b FROM `order` limit 1)) t", connection());
    }
}

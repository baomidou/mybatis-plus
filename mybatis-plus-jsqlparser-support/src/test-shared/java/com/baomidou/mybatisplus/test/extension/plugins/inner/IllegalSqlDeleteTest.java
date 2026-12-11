package com.baomidou.mybatisplus.test.extension.plugins.inner;

import org.junit.jupiter.api.Tag;

/**
 * {@code IllegalSQLInnerInterceptor} 对 DELETE 的拦截规则：where 必填、禁用 or 与 !=、 必须命中索引。
 *
 * @author miemie
 * @since 2022-04-11
 */
@Tag("unit")
class IllegalSqlDeleteTest extends IllegalSqlTestSupport {

    IllegalSqlDeleteTest() {
        registerWhereCases();
        registerIndexCases();
    }

    private void registerWhereCases() {
        addRejectSql("delete from item");
        addRejectSql("delete from item where a = 1 or b = 2", connection());
        addRejectSql("delete from item where (a = 1 or b = 2)", connection());
        addRejectSql("delete from item where a != 1", connection());

        addAcceptSql("delete from item where a = 1", connection());
    }

    private void registerIndexCases() {
        addAcceptSql("delete from item where a = 1 and b = 2", connection());

        addRejectSql("delete from item where b = 2", connection());
        addRejectSql("delete from item where c = 3", connection());
    }
}

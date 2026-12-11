package com.baomidou.mybatisplus.test.extension.plugins.inner;

import org.junit.jupiter.api.Tag;

/**
 * {@code IllegalSQLInnerInterceptor} 对 UPDATE 的拦截规则：where 必填、禁用 or 与 !=、 必须命中索引。
 *
 * @author miemie
 * @since 2022-04-11
 */
@Tag("unit")
class IllegalSqlUpdateTest extends IllegalSqlTestSupport {

    IllegalSqlUpdateTest() {
        registerWhereCases();
        registerIndexCases();
    }

    private void registerWhereCases() {
        addRejectSql("update item set a = 1");
        addRejectSql("update item set a = 1 where a = 1 or b = 2", connection());
        addRejectSql("update item set a = 1 where (a = 1 or b = 2)", connection());
        addRejectSql("update item set a = 1 where a != 1", connection());

        addAcceptSql("update item set b = 1 where a = 1", connection());
    }

    private void registerIndexCases() {
        addAcceptSql("update item set c = 1 where a = 1 and b = 2", connection());

        addRejectSql("update item set c = 1 where b = 2", connection());
        addRejectSql("update item set c = 3 where c = 3", connection());
    }
}

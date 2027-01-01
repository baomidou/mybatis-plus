package com.baomidou.mybatisplus.extension.plugins.pagination.dialects;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong
 */
@Tag("unit")
public class SQLServer2005DialectTest {

    private final SQLServer2005Dialect sqlServer2005Dialect = new SQLServer2005Dialect();

    @Test
    void shouldBuildPaginationSqlWithDistinctAndLeadingSpaces() {
        assertThat(
                sqlServer2005Dialect.buildPaginationSql("select distinct *,(select 1) from test", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(
                sqlServer2005Dialect.buildPaginationSql(" select distinct *,(select 1) from test", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(sqlServer2005Dialect.buildPaginationSql("select *,(select 1) from test", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(sqlServer2005Dialect.buildPaginationSql(" select *,(select 1) from test", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(
                sqlServer2005Dialect.buildPaginationSql("select   distinct   *,(select 1) from test", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(
                sqlServer2005Dialect.buildPaginationSql(" select   distinct *,(select 1) from test", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(sqlServer2005Dialect.buildPaginationSql("select   *,(select 1) from test", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(sqlServer2005Dialect.buildPaginationSql(" select   *,(select 1) from test", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(select 1) from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(sqlServer2005Dialect.buildPaginationSql("select * from test", 1, 10).getDialectSql()).isEqualTo(
                "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  * from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(sqlServer2005Dialect.buildPaginationSql(" select * from test", 1, 10).getDialectSql()).isEqualTo(
                "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  * from test) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(
                sqlServer2005Dialect.buildPaginationSql("SELECT DISTINCT *,(SELECT 1) FROM TEST", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(SELECT 1) FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(
                sqlServer2005Dialect.buildPaginationSql(" SELECT DISTINCT *,(SELECT 1) FROM TEST", 1, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT DISTINCT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(SELECT 1) FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(sqlServer2005Dialect.buildPaginationSql("SELECT *,(SELECT 1) FROM TEST", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(SELECT 1) FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(sqlServer2005Dialect.buildPaginationSql(" SELECT *,(SELECT 1) FROM TEST", 1, 10).getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  *,(SELECT 1) FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

        assertThat(sqlServer2005Dialect.buildPaginationSql("SELECT * FROM TEST", 1, 10).getDialectSql()).isEqualTo(
                "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  * FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");
        assertThat(sqlServer2005Dialect.buildPaginationSql(" SELECT * FROM TEST", 1, 10).getDialectSql()).isEqualTo(
                "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  * FROM TEST) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 2 AND 11 ORDER BY __row_number__");

    }

    @Test
    void shouldIgnoreOrderByInsideParenthesesRegardlessOfCase() {
        assertThat(sqlServer2005Dialect.getOrderByPart("SELECT * FROM (SELECT TOP 10 * FROM t ORDER BY id) a"))
                .isEmpty();
        assertThat(sqlServer2005Dialect.getOrderByPart("SELECT id, ROW_NUMBER() OVER(ORDER BY id) rn FROM t"))
                .isEmpty();
        assertThat(sqlServer2005Dialect.getOrderByPart("select * from (\n select top 10 * from t order by id\n) a"))
                .isEmpty();
        assertThat(
                sqlServer2005Dialect
                        .getOrderByPart("SELECT * FROM (SELECT TOP 10 * FROM t ORDER BY id) a ORDER BY name"))
                .isEqualTo("ORDER BY name");
        assertThat(sqlServer2005Dialect.getOrderByPart("select * from t where id in (1, 2) order by abs(id)"))
                .isEqualTo("order by abs(id)");
        assertThat(sqlServer2005Dialect.getOrderByPart("select * from t where name = '(' order by id"))
                .isEqualTo("order by id");
        assertThat(sqlServer2005Dialect.getOrderByPart("select * from t where name = 'order by x'")).isEmpty();

        assertThat(
                sqlServer2005Dialect.buildPaginationSql("SELECT id, ROW_NUMBER() OVER(ORDER BY id) rn FROM t", 0, 10)
                        .getDialectSql())
                .isEqualTo(
                        "WITH selectTemp AS (SELECT TOP 100 PERCENT  ROW_NUMBER() OVER (ORDER BY CURRENT_TIMESTAMP) as __row_number__,  id, ROW_NUMBER() OVER(ORDER BY id) rn FROM t) SELECT * FROM selectTemp WHERE __row_number__ BETWEEN 1 AND 10 ORDER BY __row_number__");
    }

}

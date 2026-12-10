package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.extension.plugins.inner.BaseMultiTableInnerInterceptor;
import com.baomidou.mybatisplus.jsqlparser.enums.ExpressionAppendMode;
import com.baomidou.mybatisplus.test.extension.parser.JSqlParserRenderings;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

abstract class BaseMultiTableInnerInterceptorChildrenBaseTest {

    protected abstract BaseMultiTableInnerInterceptor getInterceptor();

    protected final List<SqlCase3> sqlCases3 = new ArrayList<>();
    private final List<SqlCase2> sqlCases2 = new ArrayList<>();
    private final List<IfSupportsDataModifyingCte> dataModifyingCteCases = new ArrayList<>();

    protected void addSql3(String sql, String first, String last) {
        addSql3(sql, first, last, null);
    }

    protected void addSql3(String sql, String first, String last, Object context) {
        sqlCases3.add(new SqlCase3(sql, first, last, context));
    }

    protected void addSql2(String sql, String expected) {
        addSql2(sql, expected, null);
    }

    protected void addSql2(String sql, String expected, Object context) {
        sqlCases2.add(new SqlCase2(sql, expected, context));
    }

    protected void addSql2IfSupportsDataModifyingCte(String sql, String expected) {
        addSql3IfSupportsDataModifyingCte(sql, expected, expected);
    }

    protected void addSql3IfSupportsDataModifyingCte(String sql, String first, String last) {
        dataModifyingCteCases.add(new IfSupportsDataModifyingCte(new SqlCase3(sql, first, last, null)));
    }

    @ParameterizedTest
    @EnumSource(ExpressionAppendMode.class)
    void test(ExpressionAppendMode appendMode) {
        sqlCases3.forEach(sqlCase -> assertSql(sqlCase, appendMode));
        BaseMultiTableInnerInterceptor interceptor = getInterceptor();
        interceptor.setExpressionAppendMode(appendMode);
        sqlCases2.forEach(
                sqlCase -> assertThat(interceptor.parserSingle(sqlCase.sql(), sqlCase.context()))
                        .isEqualTo(sqlCase.expected()));
        dataModifyingCteCases.forEach(conditionalCase -> {
            SqlCase3 sqlCase = conditionalCase.sqlCase();
            if (JSqlParserRenderings.SUPPORTS_DATA_MODIFYING_CTE) {
                assertSql(sqlCase, appendMode);
            } else {
                assertThatThrownBy(() -> interceptor.parserSingle(sqlCase.sql(), null))
                        .isInstanceOf(MybatisPlusException.class).hasMessageContaining("Failed to process");
            }
        });
    }

    private void assertSql(SqlCase3 expected, ExpressionAppendMode appendMode) {
        BaseMultiTableInnerInterceptor interceptor = getInterceptor();
        interceptor.setExpressionAppendMode(appendMode);
        String expectedSql = expected.forMode(appendMode);
        assertThat(expectedSql).as("Expected SQL for %s: %s", appendMode, expected.sql()).isNotNull();
        assertThat(interceptor.parserSingle(expected.sql(), expected.context())).isEqualTo(expectedSql);
    }

    protected record SqlCase3(String sql, String first, String last, Object context) {

        String forMode(ExpressionAppendMode appendMode) {
            return appendMode == ExpressionAppendMode.LAST ? last : first;
        }
    }

    protected record IfSupportsDataModifyingCte(SqlCase3 sqlCase) {
    }

    private record SqlCase2(String sql, String expected, Object context) {
    }
}

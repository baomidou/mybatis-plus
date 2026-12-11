package com.baomidou.mybatisplus.test.extension.plugins.inner;

import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.extension.parser.JsqlParserSupport;
import com.baomidou.mybatisplus.extension.plugins.inner.BaseMultiTableInnerInterceptor;
import com.baomidou.mybatisplus.jsqlparser.enums.ExpressionAppendMode;
import com.baomidou.mybatisplus.test.extension.parser.JSqlParserRenderings;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

/**
 * {@link JsqlParserSupport} 系拦截器的 SQL 改写测试基类，任何 {@code InnerInterceptor} 实现均可继承。
 * <p>
 * {@link BaseMultiTableInnerInterceptor} 子类可用 {@link #addSql3} 分别给出 {@code FIRST} / {@code LAST} 两种追加位置的期望 SQL；其余实现用
 * {@link #addSql2} 提供单份期望即可。
 * <p>
 * 只校验“拦截还是放行”的拦截器（如 {@code IllegalSQLInnerInterceptor}）用 {@link #addRejectSql} / {@link #addAcceptSql}， 不参与 SQL 文本比对。
 *
 * @author hubin
 * @author nieqiurong
 */
@Tag("unit")
abstract class InnerInterceptorTestSupport {

    protected abstract JsqlParserSupport getInterceptor();

    protected final List<SqlCase3> sqlCases3 = new ArrayList<>();
    private final List<SqlCase2> sqlCases2 = new ArrayList<>();
    private final List<IfSupportsDataModifyingCte> dataModifyingCteCases = new ArrayList<>();
    private final List<VerdictCase> verdictCases = new ArrayList<>();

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

    /**
     * 期望拦截器拒绝该 SQL，抛出 {@link MybatisPlusException}。
     */
    protected void addRejectSql(String sql) {
        addRejectSql(sql, null);
    }

    /**
     * 期望拦截器拒绝该 SQL，{@code context} 会原样传给解析入口（如连接对象）。
     */
    protected void addRejectSql(String sql, Object context) {
        verdictCases.add(new VerdictCase(sql, context, true));
    }

    /**
     * 期望拦截器放行该 SQL，不抛异常。
     */
    protected void addAcceptSql(String sql) {
        addAcceptSql(sql, null);
    }

    /**
     * 期望拦截器放行该 SQL，{@code context} 会原样传给解析入口（如连接对象）。
     */
    protected void addAcceptSql(String sql, Object context) {
        verdictCases.add(new VerdictCase(sql, context, false));
    }

    /**
     * 单一期望的用例与追加位置无关，只验一次；其余用例按 {@link ExpressionAppendMode} 各跑一遍， 用 {@link assertAll} 汇总，避免第一种模式失败后掩盖第二种。
     */
    @Test
    void verifyRegisteredSqlCases() {
        List<Executable> executables = new ArrayList<>();
        executables.add(this::assertVerdictCases);
        executables.add(this::assertFixedCases);
        for (ExpressionAppendMode appendMode : ExpressionAppendMode.values()) {
            executables.add(() -> assertModeCases(appendMode));
        }
        assertAll(executables);
    }

    private void assertVerdictCases() {
        verdictCases.forEach(verdictCase -> {
            if (verdictCase.rejected()) {
                assertThatThrownBy(() -> getInterceptor().parserSingle(verdictCase.sql(), verdictCase.context()))
                        .as("Expected rejection: %s", verdictCase.sql()).isInstanceOf(MybatisPlusException.class);
            } else {
                assertThatCode(() -> getInterceptor().parserSingle(verdictCase.sql(), verdictCase.context()))
                        .as("Expected pass: %s", verdictCase.sql()).doesNotThrowAnyException();
            }
        });
    }

    private void assertFixedCases() {
        ExpressionAppendMode appendMode = ExpressionAppendMode.FIRST;
        JsqlParserSupport interceptor = getInterceptor();
        applyAppendMode(interceptor, appendMode);
        sqlCases2.forEach(
                sqlCase -> assertThat(interceptor.parserSingle(sqlCase.sql(), sqlCase.context()))
                        .as("Expected SQL: %s", sqlCase.sql()).isEqualTo(sqlCase.expected()));
        dataModifyingCteCases.stream().filter(IfSupportsDataModifyingCte::modeIndependent)
                .forEach(conditionalCase -> assertDataModifyingCte(conditionalCase, appendMode, interceptor));
    }

    private void assertModeCases(ExpressionAppendMode appendMode) {
        sqlCases3.forEach(sqlCase -> assertSql(sqlCase, appendMode));
        JsqlParserSupport interceptor = getInterceptor();
        applyAppendMode(interceptor, appendMode);
        dataModifyingCteCases.stream().filter(conditionalCase -> !conditionalCase.modeIndependent())
                .forEach(conditionalCase -> assertDataModifyingCte(conditionalCase, appendMode, interceptor));
    }

    private void assertDataModifyingCte(IfSupportsDataModifyingCte conditionalCase, ExpressionAppendMode appendMode,
            JsqlParserSupport interceptor) {
        SqlCase3 sqlCase = conditionalCase.sqlCase();
        if (JSqlParserRenderings.SUPPORTS_DATA_MODIFYING_CTE) {
            assertSql(sqlCase, appendMode);
        } else {
            assertThatThrownBy(() -> interceptor.parserSingle(sqlCase.sql(), sqlCase.context()))
                    .as("Expected failure for %s: %s", appendMode, sqlCase.sql())
                    .isInstanceOf(MybatisPlusException.class).hasMessageContaining("Failed to process");
        }
    }

    private void assertSql(SqlCase3 sqlCase, ExpressionAppendMode appendMode) {
        JsqlParserSupport interceptor = getInterceptor();
        applyAppendMode(interceptor, appendMode);
        String expectedSql = expectedSql(sqlCase, appendMode, interceptor);
        assertThat(expectedSql).as("Expected SQL for %s: %s", appendMode, sqlCase.sql()).isNotNull();
        assertThat(interceptor.parserSingle(sqlCase.sql(), sqlCase.context())).isEqualTo(expectedSql);
    }

    /**
     * 仅 {@link BaseMultiTableInnerInterceptor} 子类区分条件追加位置，其余实现只接受单一期望值。
     */
    private String expectedSql(SqlCase3 sqlCase, ExpressionAppendMode appendMode, JsqlParserSupport interceptor) {
        if (interceptor instanceof BaseMultiTableInnerInterceptor) {
            return sqlCase.forMode(appendMode);
        }
        if (!sqlCase.first().equals(sqlCase.last())) {
            throw new IllegalStateException("当前拦截器不区分追加位置，用例应使用 addSql2：" + sqlCase.sql());
        }
        return sqlCase.first();
    }

    private void applyAppendMode(JsqlParserSupport interceptor, ExpressionAppendMode appendMode) {
        if (interceptor instanceof BaseMultiTableInnerInterceptor multiTableInterceptor) {
            multiTableInterceptor.setExpressionAppendMode(appendMode);
        }
    }

    protected record SqlCase3(String sql, String first, String last, Object context) {

        String forMode(ExpressionAppendMode appendMode) {
            return appendMode == ExpressionAppendMode.LAST ? last : first;
        }
    }

    protected record IfSupportsDataModifyingCte(SqlCase3 sqlCase) {

        /**
         * 只给一份期望时，结果与追加位置无关，无需按模式重复验证。
         */
        boolean modeIndependent() {
            return sqlCase.first().equals(sqlCase.last());
        }
    }

    private record SqlCase2(String sql, String expected, Object context) {
    }

    private record VerdictCase(String sql, Object context, boolean rejected) {
    }
}

package com.baomidou.mybatisplus.core.toolkit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author HCL <br>
 *         Create at 2018/9/17
 */

@Tag("unit")
class StringUtilsTest {

    @Test
    void camelToUnderlineTest() {
        String s = "userId";
        assertThat(StringUtils.camelToUnderline(s)).isEqualTo("user_id");
        assertThat(StringUtils.camelToUnderline("A")).isEqualTo("a");
    }

    @Test
    void isCapitalModeTest() {
        assertThat(StringUtils.isCapitalMode("test")).isFalse();
        assertThat(StringUtils.isCapitalMode("Test")).isFalse();
        assertThat(StringUtils.isCapitalMode("teSt")).isFalse();
        assertThat(StringUtils.isCapitalMode("TEST")).isTrue();
    }

    @ParameterizedTest
    @CsvSource(value = {"`order`, order", "'order', order", "\"order\", order", "[order], order", "`姓名`, 姓名", "`名`, 名",
            "[], ||"}, quoteCharacter = '|')
    void shouldStripPairedColumnDelimiters(String column, String expected) {
        assertThat(StringUtils.getTargetColumn(column)).isEqualTo(expected);
        assertThat(StringUtils.isNotColumnName(column)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"order", "名", "姓名", "用户名", "$code"})
    void shouldPreserveUnquotedColumnNames(String column) {
        assertThat(StringUtils.getTargetColumn(column)).isEqualTo(column);
        assertThat(StringUtils.isNotColumnName(column)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\"", "'", "`order", "[order`", "order name", "order\u3000name"})
    void shouldPreserveInputWithoutPairedColumnDelimiters(String column) {
        assertThat(StringUtils.getTargetColumn(column)).isEqualTo(column);
        assertThat(StringUtils.isNotColumnName(column)).isTrue();
    }

    /**
     * 测试equals方法
     */
    @Test
    void equal() {
        assertThat(StringUtils.equals(null, null)).isTrue();
        assertThat(StringUtils.equals(null, "abc")).isFalse();
        assertThat(StringUtils.equals("abc", null)).isFalse();
        assertThat(StringUtils.equals("abc", "abc")).isTrue();
        assertThat(StringUtils.equals("abc", "ABC")).isFalse();
    }

    /**
     * 以下三例自聚合模块 {@code test.toolkit.StringUtilsTest} 并入：同一个 StringUtils 不该有两处测试。 原副本用 {@code Assert.isTrue}
     * 当断言，等于拿另一个待测工具类验证结果，这里换成 AssertJ 直接比对。
     */
    @Test
    void shouldTreatNullEmptyAndWhitespaceAsBlank() {
        assertThat(StringUtils.isBlank("")).isTrue();
        assertThat(StringUtils.isBlank(null)).isTrue();
        assertThat(StringUtils.isBlank("   ")).isTrue();
    }

    @Test
    void shouldStripInjectionPayload() {
        String originalStr = "(select*from(select sleep(if(length(database())=13,3,0))union/**/select+1)a)";
        assertThat(StringUtils.sqlInjectionReplaceBlank(originalStr))
                .isEqualTo("(selectfrom(selectsleep(if(length(database())13,3,0))union//select1)a)");
    }

    @Test
    void shouldStripEveryInjectionCharacter() {
        assertThat(StringUtils.sqlInjectionReplaceBlank("'\"<>&*+=#-;    \n\t")).isEmpty();
    }
}

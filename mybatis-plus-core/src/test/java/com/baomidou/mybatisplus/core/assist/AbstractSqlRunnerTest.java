package com.baomidou.mybatisplus.core.assist;

import com.baomidou.mybatisplus.test.User;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@Tag("unit")
class AbstractSqlRunnerTest {

    private final AbstractSqlRunner runner = mock(AbstractSqlRunner.class, CALLS_REAL_METHODS);

    @Test
    void parsesScalarIndexWithJdbcTypeAndLeavesEscapedBracesLiteral() {
        assertThat(runner.parse("select '\\{ 0 }', {0,jdbcType=VARCHAR}", "Tom"))
                .isEqualTo("select '{ 0 }', #{0,jdbcType=VARCHAR}");
    }

    @Test
    void parsesListIndicesBeforeJdbcTypeAndJavaType() {
        assertThat(
                runner.parse(
                        "select {0,jdbcType=VARCHAR}, {1,jdbcType=VARCHAR,javaType=string}", List.of("Tom", "Jerry")))
                .isEqualTo("select #{arg0[0],jdbcType=VARCHAR}, #{arg0[1],jdbcType=VARCHAR,javaType=string}");
    }

    @Test
    void keepsColonSyntaxOutOfIndexRecognition() {
        assertThat(runner.parse("{0:VARCHAR}", "Tom")).isEqualTo("#{arg0.0:VARCHAR}");
    }

    @Test
    void rejectsWhitespaceInBindingPlaceholders() {
        assertThatIllegalArgumentException().isThrownBy(() -> runner.parse("{ 0,jdbcType=VARCHAR}", "Tom"))
                .withMessageContaining("{ 0,jdbcType=VARCHAR}");
        assertThatIllegalArgumentException().isThrownBy(() -> runner.parse("{0 ,jdbcType=VARCHAR}", List.of("Tom")));
        assertThatIllegalArgumentException().isThrownBy(() -> runner.parse("{0, jdbcType=VARCHAR}", "Tom", "Jerry"));
        assertThatIllegalArgumentException().isThrownBy(() -> runner.parse("{0,jdbcType=\tVARCHAR}", (Object) null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> runner.parse("{user.\nname}", Map.of("user", new User())));
    }

    @Test
    void preservesWhitespaceInsideBracesWithoutArguments() {
        assertThat(runner.parse("select '{ 0 }'")).isEqualTo("select '{ 0 }'");
    }

    @Test
    void parsesArrayIndexBeforeTypeHandler() {
        assertThat(
                runner.parse("{0,typeHandler=org.apache.ibatis.type.StringTypeHandler}", (Object) new String[]{"Tom"}))
                .isEqualTo("#{arg0[0],typeHandler=org.apache.ibatis.type.StringTypeHandler}");
    }

    @Test
    void keepsNamedPropertiesAndOptionsForMapsAndBeans() {
        User user = new User();
        assertThat(runner.parse("{name,jdbcType=VARCHAR}", user)).isEqualTo("#{arg0.name,jdbcType=VARCHAR}");
        assertThat(runner.parse("{user.name,jdbcType=VARCHAR}", Map.of("user", user)))
                .isEqualTo("#{arg0.user.name,jdbcType=VARCHAR}");
    }
}

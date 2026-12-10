package com.baomidou.mybatisplus.core.conditions.update;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.WrapperTestSupport;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.test.User;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @author miemie
 * @since 2021-01-27
 */
@Tag("unit")
class UpdateWrapperTest extends WrapperTestSupport {

    private static final String UNSAFE_COLUMN = "age;";

    @Test
    void sqlInjectionCheckReachesNestedConditions() {
        java.util.List<UpdateWrapper<Object>> wrappers = java.util.Arrays.asList(
                new UpdateWrapper<>().checkSqlInjection().and(n -> n.eq("id = 1 or name", "x")),
                new UpdateWrapper<>().checkSqlInjection().or(n -> n.eq("id = 1 or name", "x")),
                new UpdateWrapper<>().checkSqlInjection().nested(n -> n.eq("id = 1 or name", "x")),
                new UpdateWrapper<>().checkSqlInjection().not(n -> n.eq("id = 1 or name", "x")),
                new UpdateWrapper<>().checkSqlInjection().nested(n -> n.and(inner -> inner.eq("id = 1 or name", "x"))));
        for (UpdateWrapper<Object> wrapper : wrappers) {
            assertThatThrownBy(wrapper::getSqlSegment).isInstanceOf(MybatisPlusException.class)
                    .hasMessageContaining("Discovering SQL injection column");
        }
    }

    @Test
    void nestedConditionsKeepDefaultFieldHandling() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().nested(n -> n.eq("id = 1 or name", "x"));
        assertThat(wrapper.getSqlSegment()).contains("id = 1 or name");
    }

    @Test
    void nestedChecksDoNotInspectBoundValuesOrSkippedConditions() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection()
                .nested(false, n -> n.eq("id = 1 or name", "x")).nested(n -> n.eq("name", "id = 1 or name"));
        assertThat(wrapper.getSqlSegment()).isEqualTo("((name = #{ew.paramNameValuePairs.MPGENVAL1}))");
        assertThat(wrapper.getParamNameValuePairs()).containsEntry("MPGENVAL1", "id = 1 or name");
    }

    @Test
    void setRejectsUnsafeColumnWhenChecked() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection();
        assertThatThrownBy(() -> wrapper.set(UNSAFE_COLUMN, 1)).isInstanceOf(MybatisPlusException.class);
    }

    @Test
    void setIncrByRejectsUnsafeColumnWhenChecked() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection();
        assertThatThrownBy(() -> wrapper.setIncrBy(UNSAFE_COLUMN, 1)).isInstanceOf(MybatisPlusException.class);
    }

    @Test
    void setDecrByRejectsUnsafeColumnWhenChecked() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection();
        assertThatThrownBy(() -> wrapper.setDecrBy(UNSAFE_COLUMN, 1)).isInstanceOf(MybatisPlusException.class);
    }

    @Test
    void skippedAssignmentsBypassColumnChecks() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection().set(false, UNSAFE_COLUMN, 1)
                .setIncrBy(false, UNSAFE_COLUMN, 1).setDecrBy(false, UNSAFE_COLUMN, 1);
        assertThat(wrapper.getSqlSet()).isNull();
        assertThat(wrapper.getParamNameValuePairs()).isEmpty();
    }

    @Test
    void uncheckedAssignmentsPreserveColumnText() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().set(UNSAFE_COLUMN, 1).setIncrBy(UNSAFE_COLUMN, 2)
                .setDecrBy(UNSAFE_COLUMN, 3);
        assertThat(wrapper.getSqlSet())
                .isEqualTo("age;=#{ew.paramNameValuePairs.MPGENVAL1},age;=age; + 2,age;=age; - 3");
    }

    @Test
    void checkedAssignmentsAcceptValidColumns() {
        UpdateWrapper<Object> wrapper = new UpdateWrapper<>().checkSqlInjection().set("name", "Ada")
                .setIncrBy("`order`", 2).setDecrBy("t.age", 3);
        assertThat(wrapper.getSqlSet())
                .isEqualTo("name=#{ew.paramNameValuePairs.MPGENVAL1},`order`=`order` + 2,t.age=t.age - 3");
        assertThat(wrapper.getParamNameValuePairs()).containsEntry("MPGENVAL1", "Ada");
    }

    @Test
    void parameterAliasReachesSharedLambdaUpdateView() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
        UpdateWrapper<User> wrapper = new UpdateWrapper<>();
        LambdaUpdateWrapper<User> lambda = wrapper.lambda();
        lambda.set(User::getName, "updated").and(nested -> nested.eq(User::getId, 1));
        wrapper.setParamAlias("filter");

        assertThat(lambda.getParamAlias()).isEqualTo("filter");
        assertThat(wrapper.getSqlSet()).isEqualTo("username=#{filter.paramNameValuePairs.MPGENVAL1}");
        assertThat(wrapper.getSqlSegment()).isEqualTo("((id = #{filter.paramNameValuePairs.MPGENVAL2}))");
        lambda.eq(User::getRoleId, 2);
        assertThat(wrapper.getSqlSegment()).isEqualTo(
                "((id = #{filter.paramNameValuePairs.MPGENVAL2}) AND role_id = #{filter.paramNameValuePairs.MPGENVAL3})");
    }

    @Test
    void test1() {
        UpdateWrapper<User> wrapper = new UpdateWrapper<User>().checkSqlInjection().eq("hi=1 or a", 123)
                .set("name", "a", "typeHandler=org.apache.ibatis.type.StringTypeHandler")
                .set("name", "a", "typeHandler=org.apache.ibatis.type.StringTypeHandler,jdbcType=VARCHAR").set(
                        "name", "a",
                        "typeHandler=org.apache.ibatis.type.StringTypeHandler,jdbcType=VARCHAR,numericScale=2");
        logSqlSet(
                "ss", wrapper,
                "name=#{ew.paramNameValuePairs.MPGENVAL1,typeHandler=org.apache.ibatis.type.StringTypeHandler},"
                        + "name=#{ew.paramNameValuePairs.MPGENVAL2,typeHandler=org.apache.ibatis.type.StringTypeHandler,jdbcType=VARCHAR},"
                        + "name=#{ew.paramNameValuePairs.MPGENVAL3,typeHandler=org.apache.ibatis.type.StringTypeHandler,jdbcType=VARCHAR,numericScale=2}");
        logParams(wrapper);
        assertThatThrownBy(wrapper::getSqlSegment).isInstanceOf(MybatisPlusException.class);
    }
}

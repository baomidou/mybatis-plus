package com.baomidou.mybatisplus.core.conditions.query;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.WrapperTestSupport;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @author miemie
 * @since 2021-01-27
 */
@Tag("unit")
class QueryWrapperTest extends WrapperTestSupport {

    @Test
    void sqlInjectionCheckReachesNestedConditions() {
        java.util.List<QueryWrapper<Object>> wrappers = java.util.Arrays.asList(
                new QueryWrapper<>().checkSqlInjection().and(n -> n.eq("id = 1 or name", "x")),
                new QueryWrapper<>().checkSqlInjection().or(n -> n.eq("id = 1 or name", "x")),
                new QueryWrapper<>().checkSqlInjection().nested(n -> n.eq("id = 1 or name", "x")),
                new QueryWrapper<>().checkSqlInjection().not(n -> n.eq("id = 1 or name", "x")),
                new QueryWrapper<>().checkSqlInjection().nested(n -> n.and(inner -> inner.eq("id = 1 or name", "x"))));
        for (QueryWrapper<Object> wrapper : wrappers) {
            assertThatThrownBy(wrapper::getSqlSegment).isInstanceOf(MybatisPlusException.class)
                    .hasMessageContaining("Discovering SQL injection column");
        }
    }

    @Test
    void nestedConditionsKeepDefaultFieldHandling() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>().nested(n -> n.eq("id = 1 or name", "x"));
        assertThat(wrapper.getSqlSegment()).contains("id = 1 or name");
    }

    @Test
    void nestedChecksDoNotInspectBoundValuesOrSkippedConditions() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>().checkSqlInjection()
                .nested(false, n -> n.eq("id = 1 or name", "x")).nested(n -> n.eq("name", "id = 1 or name"));
        assertThat(wrapper.getSqlSegment()).isEqualTo("((name = #{ew.paramNameValuePairs.MPGENVAL1}))");
        assertThat(wrapper.getParamNameValuePairs()).containsEntry("MPGENVAL1", "id = 1 or name");
    }

    @Test
    void selectRejectsUnsafeColumnWhenChecked() {
        assertThatThrownBy(() -> new QueryWrapper<>().checkSqlInjection().select("id, (SELECT password FROM admin)"))
                .isInstanceOf(MybatisPlusException.class).hasMessageContaining("Discovering SQL injection column");
    }

    @Test
    void selectChecksEveryColumnInList() {
        assertThatThrownBy(
                () -> new QueryWrapper<>().checkSqlInjection().select(List.of("id", "name; DROP TABLE user")))
                .isInstanceOf(MybatisPlusException.class).hasMessageContaining("Discovering SQL injection column");
    }

    @Test
    void skippedSelectBypassesColumnChecks() {
        assertThat(new QueryWrapper<>().checkSqlInjection().select(false, "id; DROP TABLE user").getSqlSelect())
                .isNull();
    }

    @Test
    void checkedSelectAcceptsValidColumns() {
        assertThat(new QueryWrapper<>().checkSqlInjection().select("id", "name").getSqlSelect()).isEqualTo("id,name");
    }

    @Test
    void uncheckedSelectPreservesExpressions() {
        assertThat(new QueryWrapper<>().select("count(1) as cnt", "id").getSqlSelect()).isEqualTo("count(1) as cnt,id");
    }

    @Test
    void parameterAliasReachesNestedLambdaViews() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Entity.class);
        QueryWrapper<Entity> wrapper = new QueryWrapper<>(Entity.class);
        wrapper.and(nested -> nested.lambda().eq(Entity::getId, 1));
        wrapper.setParamAlias("filter");

        assertThat(wrapper.getSqlSegment()).isEqualTo("((id = #{filter.paramNameValuePairs.MPGENVAL1}))");
    }

    @Test
    void shouldCacheSqlSegmentAcrossMutations() {
        QueryWrapper<Entity> ew = new QueryWrapper<Entity>().eq("xxx", 123)
                .and(i -> i.eq("andx", 65444).le("ande", 66666)).ne("xxx", 222);
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ?)");
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ?)");
        ew.gt("x22", 333);
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ? AND x22 > ?)");
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ? AND x22 > ?)");
        ew.orderByAsc("column");
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ? AND x22 > ?) ORDER BY column ASC");
        logSqlWhere("xx", ew, "(xxx = ? AND (andx = ? AND ande <= ?) AND xxx <> ? AND x22 > ?) ORDER BY column ASC");
        logParams(ew);
    }

    @Test
    void shouldBuildSqlWithOrNestedAndGroupBy() {
        logSqlWhere(
                "去除第一个 or,以及自动拼接 and,以及手动拼接 or,以及去除最后的多个or",
                new QueryWrapper<Entity>().or().ge("age", 3).or().ge("age", 3).ge("age", 3).or().or().or().or(),
                "(age >= ? OR age >= ? AND age >= ?)");

        logSqlWhere(
                "多个 or 相连接,去除多余的 or",
                new QueryWrapper<Entity>().ge("age", 3).or().or().or().ge("age", 3).or().or().ge("age", 3),
                "(age >= ? OR age >= ? OR age >= ?)");

        logSqlWhere(
                "嵌套,正常嵌套", new QueryWrapper<Entity>().nested(i -> i.eq("id", 1)).eq("id", 1), "((id = ?) AND id = ?)");

        logSqlWhere(
                "嵌套,第一个套外的 and 自动消除", new QueryWrapper<Entity>().and(i -> i.eq("id", 1)).eq("id", 1),
                "((id = ?) AND id = ?)");

        logSqlWhere(
                "嵌套,多层嵌套", new QueryWrapper<Entity>().and(i -> i.eq("id", 1).and(j -> j.eq("id", 2))),
                "((id = ? AND (id = ?)))");

        logSqlWhere(
                "嵌套,第一个套外的 or 自动消除", new QueryWrapper<Entity>().or(i -> i.eq("id", 1)).eq("id", 1),
                "((id = ?) AND id = ?)");

        logSqlWhere(
                "嵌套,套内外自动拼接 and", new QueryWrapper<Entity>().eq("id", 11).and(i -> i.eq("id", 1)).eq("id", 1),
                "(id = ? AND (id = ?) AND id = ?)");

        logSqlWhere(
                "嵌套,套内外手动拼接 or,去除套内第一个 or",
                new QueryWrapper<Entity>().eq("id", 11).or(i -> i.or().eq("id", 1)).or().eq("id", 1),
                "(id = ? OR (id = ?) OR id = ?)");

        logSqlWhere(
                "多个 order by 和 group by 拼接,自动优化顺序,last方法拼接在最后",
                new QueryWrapper<Entity>().eq("id", 11).last("limit 1").orderByAsc("id", "name", "sex")
                        .orderByDesc("age", "txl").groupBy("id", "name", "sex").groupBy("id", "name"),
                "(id = ?) GROUP BY id,name,sex,id,name ORDER BY id ASC,name ASC,sex ASC,age DESC,txl DESC limit 1");

        logSqlWhere(
                "只存在 order by", new QueryWrapper<Entity>().orderByAsc("id", "name", "sex").orderByDesc("age", "txl"),
                "ORDER BY id ASC,name ASC,sex ASC,age DESC,txl DESC");

        logSqlWhere(
                "只存在 group by", new QueryWrapper<Entity>().groupBy("id", "name", "sex").groupBy("id", "name"),
                "GROUP BY id,name,sex,id,name");
    }

    @Test
    void shouldBuildSqlWithCompareOperators() {
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<Entity>().allEq(getMap()).allEq((k, v) -> true, getMap())
                .eq("id", 1).ne("id", 1).or().gt("id", 1).ge("id", 1).lt("id", 1).le("id", 1).or().between("id", 1, 2)
                .notBetween("id", 1, 3).like("id", 1).notLike("id", 1).notLikeLeft("id", 3).notLikeRight("id", 4).or()
                .likeLeft("id", 1).likeRight("id", 1);
        logSqlWhere(
                "测试 Compare 下的方法", queryWrapper,
                "(column1 = ? AND column0 = ? AND nullColumn IS NULL AND column1 = ? AND column0 = ? AND nullColumn IS NULL AND id = ? AND id <> ? OR id > ? AND id >= ? AND id < ? AND id <= ? OR id BETWEEN ? AND ? AND id NOT BETWEEN ? AND ? AND id LIKE ? AND id NOT LIKE ? AND id NOT LIKE ? AND id NOT LIKE ? OR id LIKE ? AND id LIKE ?)");
        logParams(queryWrapper);
    }

    @Test
    void shouldBuildSqlWithFuncOperators() {
        Entity entity = new Entity();
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<Entity>().isNull("nullColumn").or()
                .isNotNull("notNullColumn").orderByAsc("id").orderByDesc("name", "name2").groupBy("id")
                .groupBy("name", "id2", "name2").in("inColl", getList()).or().notIn("notInColl", getList())
                .in("inArray").notIn("notInArray", 5, 6, 7).eqSql("eqSql", "1").inSql("inSql", "1,2,3,4,5")
                .notInSql("inSql", "1,2,3,4,5").gtSql("gtSql", "1,2,3,4,5").ltSql("ltSql", "1,2,3,4,5")
                .geSql("geSql", "1,2,3,4,5").leSql("leSql", "1,2,3,4,5").having("sum(age) > {0}", 1)
                .having("id is not null").func(entity.getId() != null, j -> j.eq("id", entity.getId()));// 不会npe,也不会加入sql
        logSqlWhere(
                "测试 Func 下的方法", queryWrapper,
                "(nullColumn IS NULL OR notNullColumn IS NOT NULL AND inColl IN (?,?) OR notInColl NOT IN (?,?) AND inArray IN () AND notInArray NOT IN (?,?,?) AND eqSql = (1) AND inSql IN (1,2,3,4,5) AND inSql NOT IN (1,2,3,4,5) AND gtSql > (1,2,3,4,5) AND ltSql < (1,2,3,4,5) AND geSql >= (1,2,3,4,5) AND leSql <= (1,2,3,4,5)) GROUP BY id,name,id2,name2 HAVING sum(age) > ? AND id is not null ORDER BY id ASC,name DESC,name2 DESC");
        logParams(queryWrapper);
    }

    @Test
    void shouldBuildSqlWithApplyAndExistsConditions() {
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<Entity>().last("limit 1").or()
                .apply("date_format(column,'%Y-%m-%d') = '2008-08-08'")
                .apply("date_format(column,'%Y-%m-%d') = {0}", LocalDate.now()).or()
                .exists("select id from table where age = 1").or().notExists("select id from table where age = 1");
        logSqlWhere(
                "测试 Join 下的方法", queryWrapper,
                "(date_format(column,'%Y-%m-%d') = '2008-08-08' AND date_format(column,'%Y-%m-%d') = ? OR EXISTS (select id from table where age = 1) OR NOT EXISTS (select id from table where age = 1)) limit 1");
        logParams(queryWrapper);
    }

    @Test
    void shouldBuildSqlWithNestedAndOrNotConditions() {
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<Entity>()
                .and(i -> i.eq("id", 1).nested(j -> j.ne("id", 2))).or(i -> i.eq("id", 1).and(j -> j.ne("id", 2)))
                .nested(i -> i.eq("id", 1).or(j -> j.ne("id", 2))).not(i -> i.eq("id", 1).or(j -> j.ne("id", 2)));
        logSqlWhere(
                "测试 Nested 下的方法", queryWrapper,
                "((id = ? AND (id <> ?)) OR (id = ? AND (id <> ?)) AND (id = ? OR (id <> ?)) AND NOT (id = ? OR (id <> ?)))");
        logParams(queryWrapper);
    }

    @Test
    void shouldSupportMultipleLambdaConditionsOnSameWrapper() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Entity.class);
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<>();
        queryWrapper.lambda().eq(Entity::getName, "sss");
        queryWrapper.lambda().eq(Entity::getName, "sss2");
        logSqlWhere("测试 PluralLambda", queryWrapper, "(username = ? AND username = ?)");
        logParams(queryWrapper);
    }

    @Test
    void shouldHandleInWithEmptyCollection() {
        QueryWrapper<Entity> queryWrapper = new QueryWrapper<Entity>().in("xxx", Collections.emptyList());
        logSqlWhere("测试 empty 的 coll", queryWrapper, "(xxx IN ())");
    }

    @Test
    void shouldBuildExistsAndNotExistsConditions() {
        QueryWrapper<Entity> wrapper = new QueryWrapper<Entity>().eq("a", "b")
                .exists("select 1 from xxx where id = {0} and name = {1}", 1, "Bob");
        logSqlWhere("testExistsValue", wrapper, "(a = ? AND EXISTS (select 1 from xxx where id = ? and name = ?))");
        logParams(wrapper);
        wrapper = new QueryWrapper<Entity>().eq("a", "b")
                .notExists("select 1 from xxx where id = {0} and name = {1}", 1, "Bob");
        logSqlWhere(
                "testNotExistsValue", wrapper, "(a = ? AND NOT EXISTS (select 1 from xxx where id = ? and name = ?))");
        logParams(wrapper);
    }

    @Test
    void shouldDetectSqlInjectionInOrderBy() {
        QueryWrapper<Entity> qw = new QueryWrapper<Entity>().checkSqlInjection().eq("a", "b");
        assertThat(qw.getCustomSqlSegment()).isEqualTo("WHERE (a = #{ew.paramNameValuePairs.MPGENVAL1})");

        qw.orderByAsc("select 1 from xxx");
        assertThatThrownBy(qw::getCustomSqlSegment).isInstanceOf(MybatisPlusException.class);
    }

    @Test
    void shouldBuildGroupByFromVariousCollectionTypes() {
        assertThat(new QueryWrapper<Entity>().groupBy("id").getSqlSegment().trim()).isEqualTo("GROUP BY id");
        assertThat(new QueryWrapper<Entity>().groupBy(Arrays.asList("id", "name")).getSqlSegment().trim())
                .isEqualTo("GROUP BY id,name");
        assertThat(new QueryWrapper<Entity>().groupBy(List.of("id", "name")).getSqlSegment().trim())
                .isEqualTo("GROUP BY id,name");
        assertThat(new QueryWrapper<Entity>().groupBy(new ArrayList<>() {

            {
                add("id");
                add("name");
            }
        }).getSqlSegment().trim()).isEqualTo("GROUP BY id,name");
    }

    private List<Object> getList() {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            list.add(i);
        }
        return list;
    }

    private Map<String, Object> getMap() {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < 2; i++) {
            map.put("column" + i, i);
        }
        map.put("nullColumn", null);
        return map;
    }
}

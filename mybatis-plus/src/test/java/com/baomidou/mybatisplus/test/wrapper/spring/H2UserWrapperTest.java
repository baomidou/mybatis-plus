package com.baomidou.mybatisplus.test.wrapper.spring;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.H2UserNameJsonTypeHandler;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserWrapperTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserWrapperTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_wrapper_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldSelectByLambdaId() {
        H2User h2User = userService.getOne(Wrappers.<H2User>lambdaQuery().eq(H2User::getTestId, 101));
        assertThat(h2User).isNotNull();
    }

    @Test
    void shouldHandleLambdaTypeHandler() {
        // 演示 json 格式 Wrapper TypeHandler 查询
        H2User h2User = userService.getOne(
                Wrappers.<H2User>lambdaQuery().apply(
                        "name={0,typeHandler=" + H2UserNameJsonTypeHandler.class.getCanonicalName() + "}",
                        "{\"id\":101,\"name\":\"Tomcat\"}"));
        assertThat(h2User).isNotNull();
    }

    @Test
    void shouldBuildEntityWrapperSelectSql() {
        QueryWrapper<H2User> ew = new QueryWrapper<>();
        ew.select("test_id, name, age");
        List<H2User> list = userService.list(ew);
        for (H2User u : list) {
            assertThat(u.getTestId()).isNotNull();
            assertThat(u.getName()).isNotNull();
            assertThat(u.getPrice()).isNull();
        }
    }

    @Test
    void shouldQueryWithParamInSelect() {
        Map<String, Object> param = new HashMap<>();
        String nameParam = "selectStmtParam";
        param.put("nameParam", nameParam);
        param.put("ageFrom", 1);
        param.put("ageTo", 100);
        List<H2User> list = userService.queryWithParamInSelectStatememt(param);
        assertThat(list).isNotNull();
        for (H2User u : list) {
            assertThat(u.getName()).isEqualTo(nameParam);
            assertThat(u.getTestId()).isNotNull();
        }
    }

    @Test
    void shouldSelectCountWithParam() {
        Map<String, Object> param = new HashMap<>();
        String nameParam = "selectStmtParam";
        param.put("nameParam", nameParam);
        param.put("ageFrom", 1);
        param.put("ageTo", 100);
        int count = userService.selectCountWithParamInSelectItems(param);
        assertThat(count).isNotEqualTo(0);
    }

    @Test
    void shouldHandleSpaceCharacter() {
        assertThat(StringUtils.isNotBlank(" ")).isFalse();
        assertThat(StringUtils.checkValNotNull(" ")).isTrue();
        H2User h2User = new H2User();
        h2User.setName(" ");
        assertThat(CollectionUtils.isEmpty(userService.list(new QueryWrapper<>(h2User).gt("age", 1).lt("age", 5))))
                .isTrue();
    }

    @Test
    void shouldPreventSqlInjectionByCustomSqlSegment() {
        // Preparing: select * from zz_service_h2user WHERE (name LIKE ?)
        // Parameters: %y%%(String)
        List<H2User> h2Users = userService.testCustomSqlSegment(new QueryWrapper<H2User>().like("name", "y%"));
        assertThat(h2Users.size()).isEqualTo(2);
    }

    @Test
    void shouldSetWrapperAliasByParam() {
        // Preparing: select * from zz_service_h2user WHERE (name LIKE ?)
        // Parameters: %y%%(String)
        List<H2User> h2Users = userService.testWrapperSetAliasByParam(new QueryWrapper<H2User>().like("name", "y%"));
        assertThat(h2Users.size()).isEqualTo(2);
    }

    @Test
    void shouldQueryWithMultiWrapper() {
        // Preparing: select * from zz_service_h2user a inner join zz_service_h2user b on a.name=b.name WHERE (a.name LIKE ?) and (b.name = ?)
        // Parameters: %y%%(String), Jerry(String)
        QueryWrapper<H2User> leftTable = new QueryWrapper<H2User>() {

            @Override
            protected String columnToString(String column) {
                return "a." + super.columnToString(column);
            }
        }.like("name", "y%");
        QueryWrapper<H2User> rightTable = new QueryWrapper<H2User>() {

            @Override
            protected String columnToString(String column) {
                return "b." + super.columnToString(column);
            }
        }.eq("name", "Jerry");
        List<H2User> h2Users = userService.testMultiWrapperQuery(leftTable, rightTable);
        assertThat(h2Users.size()).isEqualTo(1);
    }

    @Test
    void shouldSetUpdateWrapperAliasByParam() {
        H2User user = new H2User("aliasBefore", AgeEnum.ONE);
        assertThat(userService.save(user)).isTrue();

        UpdateWrapper<H2User> updateWrapper = new UpdateWrapper<H2User>().set("name", "aliasAfter")
                .eq("test_id", user.getTestId());

        assertThat(h2UserMapper.testUpdateWrapperSetAliasByParam(updateWrapper)).isEqualTo(1);
        assertThat(userService.getById(user.getTestId()).getName()).isEqualTo("aliasAfter");
    }

    @Test
    void shouldQueryWithGroupByOrderBy() {
        // 自带 group by / order by 的自定义语句再叠分页：分页只截断行数，不改列
        List<Map<?, ?>> rows = userService.mySelectMaps();
        assertThat(rows).isNotEmpty().hasSizeLessThanOrEqualTo(3);
        rows.forEach(row -> assertThat(new HashSet<Object>(row.keySet())).contains("NAME", "COUNT(AGE)"));
    }

    @Test
    void shouldClearSimpleWrapper() {
        userService.save(new H2User("逗号", AgeEnum.TWO));
        QueryWrapper<H2User> queryWrapper = new QueryWrapper<H2User>().eq("name", "咩咩");
        assertThat(userService.count(queryWrapper)).isEqualTo(0);
        queryWrapper.clear();
        queryWrapper.eq("name", "逗号");
        assertThat(userService.count(queryWrapper)).isEqualTo(1);
        UpdateWrapper<H2User> updateWrapper = new UpdateWrapper<>();
        updateWrapper.set("name", "逗号二号");
        assertThat(userService.update(updateWrapper.eq("name", "逗号一号"))).isFalse();
        updateWrapper.clear();
        updateWrapper.set("name", "逗号一号");
        assertThat(userService.update(updateWrapper.eq("name", "逗号"))).isTrue();
    }

    @Test
    void shouldClearLambdaWrapper() {
        userService.save(new H2User("小红", AgeEnum.TWO));
        LambdaQueryWrapper<H2User> lambdaQueryWrapper = new QueryWrapper<H2User>().lambda().eq(H2User::getName, "小宝");
        lambdaQueryWrapper.orderByDesc(H2User::getName);
        assertThat(userService.count(lambdaQueryWrapper)).isEqualTo(0);
        lambdaQueryWrapper.clear();
        lambdaQueryWrapper.eq(H2User::getName, "小红");
        assertThat(userService.count(lambdaQueryWrapper)).isEqualTo(1);
        LambdaUpdateWrapper<H2User> lambdaUpdateWrapper = new UpdateWrapper<H2User>().lambda()
                .set(H2User::getName, "小红二号");
        assertThat(userService.update(lambdaUpdateWrapper.eq(H2User::getName, "小红一号"))).isFalse();
        lambdaUpdateWrapper.clear();
        lambdaUpdateWrapper.set(H2User::getName, "小红一号");
        assertThat(userService.update(lambdaUpdateWrapper.eq(H2User::getName, "小红"))).isTrue();
    }

    @Test
    void shouldBuildSameLambdaConditionsAcrossWrappers() {
        for (int i = 0; i < 2; i++) {
            assertThat(
                    Wrappers.<H2User>lambdaQuery().eq(H2User::getAge, 2).eq(H2User::getName, 2).eq(H2User::getPrice, 2)
                            .getTargetSql())
                    .isEqualTo("(age = ? AND name = ? AND price = ?)");
        }
    }

    @Test
    void shouldHandleUncheckedTypes() {
        // 特征化：重复列名不去重，group by 拼在 order by 前面
        String segment = " GROUP BY age,test_type,age,test_type ORDER BY age ASC,age ASC,age ASC,deleted ASC,"
                + "age ASC,test_type ASC,deleted DESC,price DESC,deleted DESC,test_type DESC";

        assertThat(
                Wrappers.<H2User>lambdaQuery().select(H2User::getAge, H2User::getAge)
                        .select(true, H2User::getDeleted, H2User::getDeleted)
                        .orderBy(true, true, H2User::getAge, H2User::getAge)
                        .orderByAsc(H2User::getAge, H2User::getDeleted)
                        .orderByAsc(true, H2User::getAge, H2User::getTestType)
                        .orderByDesc(H2User::getDeleted, H2User::getPrice)
                        .orderByDesc(true, H2User::getDeleted, H2User::getTestType)
                        .groupBy(H2User::getAge, H2User::getTestType).groupBy(true, H2User::getAge, H2User::getTestType)
                        .getTargetSql())
                .isEqualTo(segment);

        // 链式包装自己不给 SQL，得从它包着的 wrapper 上取
        assertThat(
                new LambdaQueryChainWrapper<>(H2User.class).select(H2User::getAge)
                        .select(true, H2User::getDeleted, H2User::getDeleted)
                        .orderBy(true, true, H2User::getAge, H2User::getAge)
                        .orderByAsc(H2User::getAge, H2User::getDeleted)
                        .orderByAsc(true, H2User::getAge, H2User::getTestType)
                        .orderByDesc(H2User::getDeleted, H2User::getPrice)
                        .orderByDesc(true, H2User::getDeleted, H2User::getTestType)
                        .groupBy(H2User::getAge, H2User::getTestType).groupBy(true, H2User::getAge, H2User::getTestType)
                        .getWrapper().getTargetSql())
                .isEqualTo(segment);

        // 重写方法保留支持.
        int[] called = new int[5];
        LambdaQueryChainWrapper<H2User> overridden = new LambdaQueryChainWrapper<>(H2User.class) {

            @Override
            protected LambdaQueryChainWrapper<H2User> doOrderByDesc(boolean condition, SFunction<H2User, ?> column,
                    List<SFunction<H2User, ?>> columns) {
                called[0]++;
                return super.doOrderByDesc(condition, column, columns);
            }

            @Override
            protected LambdaQueryChainWrapper<H2User> doOrderByAsc(boolean condition, SFunction<H2User, ?> column,
                    List<SFunction<H2User, ?>> columns) {
                called[1]++;
                return super.doOrderByAsc(condition, column, columns);
            }

            @Override
            protected LambdaQueryChainWrapper<H2User> doOrderBy(boolean condition, boolean isAsc,
                    SFunction<H2User, ?> column, List<SFunction<H2User, ?>> columns) {
                called[2]++;
                return super.doOrderBy(condition, isAsc, column, columns);
            }

            @Override
            protected LambdaQueryChainWrapper<H2User> doGroupBy(boolean condition, SFunction<H2User, ?> column,
                    List<SFunction<H2User, ?>> columns) {
                called[3]++;
                return super.doGroupBy(condition, column, columns);
            }

            @Override
            protected LambdaQueryChainWrapper<H2User> doSelect(boolean condition, List<SFunction<H2User, ?>> columns) {
                called[4]++;
                return super.doSelect(condition, columns);
            }
        };
        overridden.select(H2User::getAge).select(true, H2User::getDeleted, H2User::getDeleted)
                .orderBy(true, true, H2User::getAge, H2User::getAge).orderByAsc(H2User::getAge, H2User::getDeleted)
                .orderByAsc(true, H2User::getAge, H2User::getTestType).orderByDesc(H2User::getDeleted, H2User::getPrice)
                .orderByDesc(true, H2User::getDeleted, H2User::getTestType).groupBy(H2User::getAge, H2User::getTestType)
                .groupBy(true, H2User::getAge, H2User::getTestType);
        assertThat(called).as("五个受保护的钩子方法都得被子类重写接住").doesNotContain(0);
        assertThat(overridden.getWrapper().getTargetSql()).isEqualTo(segment);
    }
}

package com.baomidou.mybatisplus.test.page.spring;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.*;
import java.util.List;

import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserPageTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserPageTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_page_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldOrderByInPage() {
        // test https://gitee.com/baomidou/mybatis-plus/issues/I4BGE2
        Page<H2User> page = Page.of(1, 10);
        assertThat(
                userService.page(page, Wrappers.<H2User>query().select("test_id,name").orderByDesc("test_id"))
                        .getPages() > 0)
                .isTrue();
        assertThat(userService.page(page, Wrappers.<H2User>lambdaQuery().orderByDesc(H2User::getTestId)).getPages() > 0)
                .isTrue();
    }

    @Test
    void shouldHandleNegativePageSize() {
        Page<H2User> page = Page.of(1, -1);
        userService.lambdaQuery().page(page);
        assertThat(page.getTotal()).isEqualTo(0);
        assertThat(page.getRecords().size()).isEqualTo(userService.lambdaQuery().list(Page.of(1, -1, false)).size());
    }

    @Test
    void shouldListMapsByPage() {
        assertThat(userService.count()).isEqualTo(userService.listMaps().size());
        assertThat(userService.page(new Page<>(1, 2)).getRecords().size())
                .isEqualTo(userService.listMaps(new Page<>(1, 2)).size());
        assertThat(userService.page(new Page<>(2, 2)).getRecords().size())
                .isEqualTo(userService.listMaps(new Page<>(2, 2)).size());

        assertThat(userService.listMaps(new Page<>(1, 2, false)).size())
                .isEqualTo(userService.pageMaps(new Page<>(1, 2, false)).getRecords().size());
        assertThat(userService.listMaps(new Page<>(2, 2, false)).size())
                .isEqualTo(userService.pageMaps(new Page<>(2, 2, false)).getRecords().size());

        assertThat(userService.listMaps(new Page<>(1, 2, false), Wrappers.emptyWrapper()).size())
                .isEqualTo(userService.pageMaps(new Page<>(1, 2, false), Wrappers.emptyWrapper()).getRecords().size());
        assertThat(userService.listMaps(new Page<>(2, 2, false), Wrappers.emptyWrapper()).size())
                .isEqualTo(userService.pageMaps(new Page<>(2, 2, false), Wrappers.emptyWrapper()).getRecords().size());
    }

    @Test
    void shouldListByPage() {
        assertThat(userService.count()).isEqualTo(userService.list().size());
        assertThat(userService.page(new Page<>(1, 2)).getRecords().size())
                .isEqualTo(userService.list(new Page<>(1, 2)).size());
        assertThat(userService.page(new Page<>(2, 2)).getRecords().size())
                .isEqualTo(userService.list(new Page<>(2, 2)).size());
        assertThat(userService.page(new Page<>(1, 2, false), Wrappers.emptyWrapper()).getRecords().size())
                .isEqualTo(userService.list(new Page<>(1, 2, false), Wrappers.emptyWrapper()).size());

        List<H2User> list = userService.list(new Page<>(2, 2, false));

        assertThat(userService.page(new Page<>(2, 2, false), Wrappers.emptyWrapper()).getRecords().size())
                .isEqualTo(userService.list(new Page<>(2, 2, false), Wrappers.emptyWrapper()).size());
    }

    @Test
    void shouldBuildOrderByExpression() {
        Page<H2User> page = new Page<>();
        page.addOrder(OrderItem.withExpression("""
                CASE
                  WHEN age > 1 THEN 2
                  WHEN age < 1 THEN 1
                END
                """));
        page.addOrder(OrderItem.withExpression("""
                CASE
                  WHEN name IS NOT NULL THEN 0
                  ELSE 1
                END
                """, false));
        assertThatCode(() -> userService.page(page)).doesNotThrowAnyException();
    }

    /**
     * 测试自定义注入的分页方法：分页插件按参数类型找 IPage，不看 @Param 名字， 参数位置调换或名字对不上照样分页；searchCount=false 时不查总数。
     */
    @Test
    void shouldPaginateWithCustomInjectedMethodAndSkipCount() {
        Page<H2User> page = new Page<>();
        IPage<H2User> result = h2UserMapper.testPage1(new H2User(), page);
        // 分页结果原地写回传入的 page，返回值就是它
        assertThat(result).isSameAs(page);
        assertThat(result.getSize()).isEqualTo(10L);
        assertThat(result.getRecords()).hasSize((int) Math.min(result.getSize(), result.getTotal()));
        assertThat(result.getPages()).isEqualTo((result.getTotal() + result.getSize() - 1) / result.getSize());

        Page<H2User> firstPage = new Page<>(1, 3);
        Page<H2User> secondPage = new Page<>(2, 3);
        // testPage2 的 IPage 挂在 @Param("user") 上，"page" 反而是实体参数
        assertThat(h2UserMapper.testPage2(secondPage, new H2User())).isSameAs(secondPage);
        h2UserMapper.testPage1(new H2User(), firstPage);
        assertThat(secondPage.getRecords()).hasSize(3);
        List<Long> firstIds = firstPage.getRecords().stream().map(H2User::getTestId).collect(toList());
        List<Long> secondIds = secondPage.getRecords().stream().map(H2User::getTestId).collect(toList());
        // 主键不重叠才说明 offset 真的加上了
        assertThat(firstIds).isNotEmpty().doesNotContainAnyElementsOf(secondIds);

        Page<H2User> noCount = new Page<>(1, 3, false);
        h2UserMapper.testPage1(new H2User(), noCount);
        assertThat(noCount.getRecords()).hasSize(3);
        assertThat(noCount.getTotal()).as("searchCount=false 不该发 count 语句").isZero();
    }
}

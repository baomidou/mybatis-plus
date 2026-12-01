package com.baomidou.mybatisplus.test.cache;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.apache.ibatis.annotations.CacheNamespace;
import org.apache.ibatis.annotations.ResultType;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.cache.Cache;
import org.apache.ibatis.executor.result.DefaultResultHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-06-23
 */
@Tag("integration")
class PageCacheTest extends DbTestSupport<PageCacheTest.PageCacheMapper> {

    @Test
    void page() {
        Cache cache = sqlSessionFactory.getConfiguration().getCache(PageCacheMapper.class.getName());
        assertThat(cache).as("使用 @CacheNamespace 指定了使用缓存").isNotNull();
        final long total = 5;
        final long size = 3;
        doTestAutoCommit(m -> {
            Page<PageCache> page = new Page<>(1, size);
            IPage<PageCache> result = m.selectPage(page, null);
            assertThat(page).as("对象是同一个").isEqualTo(result);
            assertThat(result.getTotal()).isEqualTo(total);
            assertThat(result.getRecords().size()).isEqualTo(size);
        });
        assertThat(cache.getSize()).as("一条count缓存一条分页缓存").isEqualTo(2);

        doTestAutoCommit(m -> {
            Page<PageCache> page = new Page<>(1, size);
            IPage<PageCache> result = m.selectPage(page, null);
            assertThat(page).isEqualTo(result);
            assertThat(result.getTotal()).isEqualTo(total);
            assertThat(result.getRecords().size()).isEqualTo(size);
        });
        assertThat(cache.getSize()).as("因为命中缓存了所以还是2条").isEqualTo(2);

        doTestAutoCommit(m -> {
            Page<PageCache> page = new Page<>(1, size);
            page.addOrder(OrderItem.asc("id"));
            IPage<PageCache> result = m.selectPage(page, null);
            assertThat(page).isEqualTo(result);
            assertThat(result.getTotal()).isEqualTo(total);
            assertThat(result.getRecords().size()).isEqualTo(size);
        });
        assertThat(cache.getSize()).as("条件不一样了,缓存变为3条").isEqualTo(3);

        doTestAutoCommit(m -> m.insert(new PageCache()));
        assertThat(cache.getSize()).as("update 操作清除了所有缓存").isEqualTo(0);

        doTestAutoCommit(m -> {
            Page<PageCache> page = new Page<>(1, size);
            IPage<PageCache> result = m.selectPage(page, null);
            assertThat(page).isEqualTo(result);
            assertThat(result.getTotal()).isEqualTo(total + 1);
            assertThat(result.getRecords().size()).isEqualTo(size);
        });
        assertThat(cache.getSize()).as("一条count缓存一条分页缓存").isEqualTo(2);

        doTest(i -> {
            Page<?> page = new Page<>(1, size);
            page.setCountId("otherCount");
            i.otherPage(page, new Tj());
        });
    }

    /**
     * 结果交给 ResultHandler 时，分页插件拼的 limit 仍然生效，但 records/total 回填不到 page 上。
     */
    @Test
    void handlerTest() {
        DefaultResultHandler first = new DefaultResultHandler();
        Page<PageCache> firstPage = new Page<>(1, 2);
        doTest(i -> i.otherPageHandler(firstPage, new Tj(), first));
        assertThat(first.getResultList()).hasSize(2).extracting("id").containsExactly(1L, 2L);
        assertThat(firstPage.getRecords()).isEmpty();
        assertThat(firstPage.getTotal()).isZero();

        DefaultResultHandler second = new DefaultResultHandler();
        Page<PageCache> secondPage = new Page<>(2, 2);
        doTest(i -> i.otherPageHandler(secondPage, new Tj(), second));
        // 翻页只改 SQL 的 offset，page 自身的状态没人写
        assertThat(second.getResultList()).extracting("id").containsExactly(3L, 4L);
        assertThat(secondPage.getCurrent()).isEqualTo(2L);
        assertThat(secondPage.getSize()).isEqualTo(2L);
        assertThat(secondPage.getRecords()).isEmpty();
    }

    @Test
    void appliesRowBoundsOnlyToDataRows() {
        doTest(mapper -> {
            Page<?> page = new Page<>(1, 3);
            List<Long> ids = mapper.pageIds(page, new RowBounds(1, 1));
            assertThat(page.getTotal()).isEqualTo(5);
            assertThat(ids).containsExactly(2L);
        });
    }

    @Override
    protected List<Interceptor> interceptors() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        return Collections.singletonList(interceptor);
    }

    @Override
    protected String tableDataSql() {
        return """
                insert into page_cache(id,name) values
                    (1,'1'), (2,'2'), (3,'3'), (4,'4'), (5,'5');
                """;
    }

    @Override
    protected List<String> tableSql() {
        return Arrays.asList("drop table if exists page_cache", """
                CREATE TABLE IF NOT EXISTS page_cache (
                    id BIGINT NOT NULL,
                    name VARCHAR(30) NULL DEFAULT NULL,
                    PRIMARY KEY (id)
                )
                """);
    }

    @Data
    public static class Tj {

        private boolean name = true;
    }

    @CacheNamespace
    public interface PageCacheMapper extends BaseMapper<PageCache> {

        @Select("<script>select * from page_cache where <if test=\"tj.name\">name is not null</if></script>")
        Page<PageCache> otherPage(Page<?> page, PageCacheTest.Tj tj);

        @Select("select id from page_cache order by id")
        List<Long> pageIds(Page<?> page, RowBounds bounds);

        @ResultType(PageCache.class)
        @Select("<script>select * from page_cache where <if test=\"tj.name\">name is not null</if></script>")
        void otherPageHandler(Page<?> page, PageCacheTest.Tj tj, ResultHandler handler);

        @Select("<script>select count(0) from page_cache where <if test=\"tj.name\">name is not null</if></script>")
        Long otherCount(PageCacheTest.Tj tj);
    }

    @Data
    public static class PageCache implements Serializable {

        private Long id;
        private String name;
    }
}

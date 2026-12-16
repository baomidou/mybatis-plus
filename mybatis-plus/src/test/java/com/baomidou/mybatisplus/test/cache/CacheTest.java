package com.baomidou.mybatisplus.test.cache;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.enums.SqlMethod;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.toolkit.SqlHelper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.cache.Cache;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ExecutorType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缓存行为测试（不依赖 Spring 容器）。
 */
@Tag("integration")
class CacheTest extends DbTestSupport<CacheMapper> {

    private static final String CACHE_DATA = """
            DELETE FROM t_cache;
            INSERT INTO t_cache VALUES (1, 'a'), (2, 'b'), (3, 'c'), (4, 'd'), (5, 'e');
            """;

    @Override
    protected List<String> tableSql() {
        return Arrays.asList("drop table if exists t_cache", """
                CREATE TABLE IF NOT EXISTS t_cache (
                    id BIGINT NOT NULL PRIMARY KEY,
                    name VARCHAR(30) NULL DEFAULT NULL
                )
                """);
    }

    @Override
    protected String tableDataSql() {
        return CACHE_DATA;
    }

    @Override
    protected List<InnerInterceptor> interceptors() {
        return List.of(new PaginationInnerInterceptor());
    }

    @Override
    protected Consumer<Configuration> consumer() {
        return configuration -> {
            configuration.setMapUnderscoreToCamelCase(true);
            configuration.setDefaultExecutorType(ExecutorType.REUSE);
            configuration.setCacheEnabled(true);
        };
    }

    @BeforeEach
    void setUp() {
        getCache().clear();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM t_cache WHERE id > 5");
        getCache().clear();
    }

    @Test
    void shouldCachePageResults() {
        Cache cache = getCache();
        IPage<CacheModel> cacheModelIPage1 = page(new Page<>(1, 3), new QueryWrapper<>());
        IPage<CacheModel> cacheModelIPage2 = page(new Page<>(1, 3), new QueryWrapper<>());
        assertThat(cache.getSize()).isEqualTo(2);
        assertThat(cacheModelIPage2.getTotal()).isEqualTo(cacheModelIPage1.getTotal());
        assertThat(cacheModelIPage2.getRecords().size()).isEqualTo(cacheModelIPage1.getRecords().size());
        IPage<CacheModel> cacheModelIPage3 = page(new Page<>(2, 3), new QueryWrapper<>());
        assertThat(cacheModelIPage3.getTotal()).isEqualTo(cacheModelIPage1.getTotal());
        assertThat(cacheModelIPage3.getRecords().size()).isEqualTo(2);
        assertThat(cache.getSize()).isEqualTo(3);
        IPage<CacheModel> cacheModelIPage4 = page(new Page<>(2, 3, false), new QueryWrapper<>());
        assertThat(cacheModelIPage4.getTotal()).isEqualTo(0L);
        assertThat(cacheModelIPage4.getRecords().size()).isEqualTo(2);
        assertThat(cache.getSize()).isEqualTo(3);
        IPage<CacheModel> cacheModelIPage5 = page(new Page<>(2, 3, true), new QueryWrapper<>());
        assertThat(cacheModelIPage3.getTotal()).isEqualTo(cacheModelIPage5.getTotal());
        assertThat(cacheModelIPage5.getRecords().size()).isEqualTo(2);
        IPage<CacheModel> cacheModelIPage6 = page(new Page<>(1, 3, true), new QueryWrapper<CacheModel>().ge("id", 2L));
        assertThat(cacheModelIPage6.getTotal()).isEqualTo(4);
        assertThat(cacheModelIPage6.getRecords().size()).isEqualTo(3);
        IPage<CacheModel> cacheModelIPage7 = page(new Page<>(1, 3, false), new QueryWrapper<CacheModel>().ge("id", 2L));
        assertThat(cacheModelIPage7.getTotal()).isEqualTo(0L);
        assertThat(cacheModelIPage7.getRecords().size()).isEqualTo(3);
        IPage<CacheModel> cacheModelIPage8 = page(new Page<>(1, 3, false), new QueryWrapper<CacheModel>().ge("id", 3L));
        assertThat(cacheModelIPage8.getTotal()).isEqualTo(0L);
        assertThat(cacheModelIPage8.getRecords().size()).isEqualTo(3);
        cacheModelIPage8 = page(new Page<>(1, 3, false), new QueryWrapper<CacheModel>().ge("id", 3L));
        assertThat(cacheModelIPage8.getTotal()).isEqualTo(0L);
        assertThat(cacheModelIPage8.getRecords().size()).isEqualTo(3);
        IPage<CacheModel> cacheModelIPage9 = page(new Page<>(1, 3, true), new QueryWrapper<CacheModel>().ge("id", 3L));
        assertThat(cacheModelIPage9.getTotal()).isEqualTo(3L);
        assertThat(cacheModelIPage9.getRecords().size()).isEqualTo(3);
        cacheModelIPage9 = page(new Page<>(1, 3, true), new QueryWrapper<CacheModel>().ge("id", 3L));
        assertThat(cacheModelIPage9.getTotal()).isEqualTo(3L);
        assertThat(cacheModelIPage9.getRecords().size()).isEqualTo(3);
    }

    @Test
    void shouldClearCacheOnBatchUpdate() {
        CacheModel model = new CacheModel("靓仔");
        doTestAutoCommit(m -> assertThat(m.insert(model)).isEqualTo(1));
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        doTestAutoCommit(m -> assertThat(m.selectById(model.getId()).getName()).isEqualTo("靓仔"));
        assertThat(cache.getSize()).isEqualTo(1);
        updateBatchById(new CacheModel(model.getId(), "旺仔"));
        assertThat(cache.getSize()).isEqualTo(0);
        doTestAutoCommit(m -> assertThat(m.selectById(model.getId()).getName()).isEqualTo("旺仔"));
        assertThat(cache.getSize()).isEqualTo(1);
    }

    @Test
    void shouldCacheDifferentOrderCombinations() {
        Cache cache = getCache();
        cache.clear();
        Page<CacheModel> page = new Page<>(1, 10, false);
        page.setOrders(Collections.singletonList(OrderItem.asc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(1);
        page.setOrders(Arrays.asList(OrderItem.asc("id"), OrderItem.asc("name")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(2);
        page.setOrders(Arrays.asList(OrderItem.asc("name"), OrderItem.asc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(3);
        page.setOrders(Collections.singletonList(OrderItem.desc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(4);
        page = new Page<>(1, 10, true);
        page.setOrders(Collections.singletonList(OrderItem.asc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(5);
        page.setOrders(Arrays.asList(OrderItem.asc("id"), OrderItem.asc("name")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(5);
        page.setOrders(Arrays.asList(OrderItem.asc("name"), OrderItem.asc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(5);
        page.setOrders(Collections.singletonList(OrderItem.desc("id")));
        page(page);
        assertThat(cache.getSize()).isEqualTo(5);
    }

    @Test
    void shouldCacheWithCustomPageOffset() {
        Cache cache = getCache();
        cache.clear();
        CustomPage<CacheModel> page1 = new CustomPage<>(2, 10, false);
        assertThat(cache.getSize()).isEqualTo(0);
        page(page1);
        assertThat(cache.getSize()).isEqualTo(1);
        page(page1);
        assertThat(cache.getSize()).isEqualTo(1);
        //页数其他条件不变，改变分页偏移量的骚操作.
        page1.setOffset(12L);
        page(page1);
        assertThat(cache.getSize()).isEqualTo(2);
        page(page1);
        assertThat(cache.getSize()).isEqualTo(2);
    }

    private <P extends IPage<CacheModel>> P page(P page, Wrapper<CacheModel> queryWrapper) {
        doTestAutoCommit(m -> m.selectPage(page, queryWrapper));
        return page;
    }

    private <P extends IPage<CacheModel>> P page(P page) {
        return page(page, null);
    }

    private void updateBatchById(CacheModel... models) {
        SqlHelper.executeBatch(
                sqlSessionFactory, LogFactory.getLog(getClass()), List.of(models), 1000, (sqlSession, entity) -> {
                    MapperMethod.ParamMap<CacheModel> param = new MapperMethod.ParamMap<>();
                    param.put(Constants.ENTITY, entity);
                    return sqlSession
                            .update(SqlHelper.getSqlStatement(CacheMapper.class, SqlMethod.UPDATE_BY_ID), param);
                });
    }

    private Cache getCache() {
        return sqlSessionFactory.getConfiguration().getCache(CacheMapper.class.getName());
    }
}

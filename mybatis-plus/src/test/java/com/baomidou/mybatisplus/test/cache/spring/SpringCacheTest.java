package com.baomidou.mybatisplus.test.cache.spring;

import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.cache.CacheMapper;
import com.baomidou.mybatisplus.test.cache.CacheModel;
import org.apache.ibatis.cache.Cache;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 依赖 Spring 事务与容器管理的缓存清理测试。
 */
@SpringJUnitConfig(CacheConfig.class)
@Tag("integration")
class SpringCacheTest extends SpringDbTestSupport {

    private static final String CACHE_DATA = """
            DELETE FROM t_cache;
            INSERT INTO t_cache VALUES (1, 'a'), (2, 'b'), (3, 'c'), (4, 'd'), (5, 'e');
            """;

    @Override
    protected List<String> tableSql() {
        return List.of("""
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

    @Autowired
    private CacheRepository cacheService;

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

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
    void shouldClearCacheOnBatchTransactionalClear1() {
        Cache cache = getCache();
        long id = cacheService.batchTransactionalClear1();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel.getName()).isEqualTo("旺仔");
    }

    @Test
    void shouldClearCacheOnBatchTransactionalClear2() {
        long id = cacheService.batchTransactionalClear2();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel.getName()).isEqualTo("小红");
    }

    @Test
    void shouldRetainCacheOnBatchTransactionalClear3() {
        long id = cacheService.batchTransactionalClear3();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(1);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel.getName()).isEqualTo("小红");
    }

    @Test
    void shouldClearCacheOnBatchTransactionalClear4() {
        long id = cacheService.batchTransactionalClear4();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel.getName()).isEqualTo("旺仔");
    }

    @Test
    void shouldNotFindResultAfterBatchTransactionalClear5() {
        long id = cacheService.batchTransactionalClear5();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel).isNull();
    }

    @Test
    void shouldNotFindResultAfterBatchTransactionalClear6() {
        long id = cacheService.batchTransactionalClear6();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel).isNull();
    }

    @Test
    void shouldNotFindResultAfterBatchTransactionalClear7() {
        long id = cacheService.batchTransactionalClear7();
        Cache cache = getCache();
        assertThat(cache.getSize()).isEqualTo(0);
        CacheModel cacheModel = cacheService.getById(id);
        assertThat(cache.getSize()).isEqualTo(1);
        assertThat(cacheModel).isNull();
    }

    private Cache getCache() {
        return sqlSessionFactory.getConfiguration().getCache(CacheMapper.class.getName());
    }
}

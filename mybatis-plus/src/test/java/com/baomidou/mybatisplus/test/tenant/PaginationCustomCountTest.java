package com.baomidou.mybatisplus.test.tenant;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.ReplacePlaceholderInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.DbTestSupport;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.annotations.CacheNamespace;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.sql.Connection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class PaginationCustomCountTest extends DbTestSupport<PaginationCustomCountTest.PaginationCountMapper> {

    private int tenantId = 1;

    @ParameterizedTest
    @EnumSource(value = ExecutorType.class, names = {"SIMPLE", "REUSE"})
    void customCountFollowsTenantWithinSession(ExecutorType executorType) {
        try (SqlSession session = sqlSession(executorType)) {
            PaginationCountMapper countMapper = session.getMapper(mapper);
            Page<Integer> empty = countMapper.page(pageWithCount("countItems"));
            assertThat(empty.getTotal()).isZero();
            assertThat(empty.getRecords()).isEmpty();

            if (executorType == ExecutorType.REUSE) {
                // 只清一级缓存，保留 PreparedStatement 以验证语句复用。
                session.clearCache();
            }
            tenantId = 2;
            Page<Integer> populated = countMapper.page(pageWithCount("countItems"));
            assertThat(populated.getTotal()).isEqualTo(3);
            assertThat(populated.getRecords()).containsExactly(1, 2, 3);
        }
    }

    @Test
    void secondLevelCacheSeparatesCustomCountsByTenant() {
        doTestAutoCommit(m -> assertThat(m.page(pageWithCount("countItems")).getTotal()).isZero());
        tenantId = 2;
        doTest(m -> assertThat(m.page(pageWithCount("countItems")).getTotal()).isEqualTo(3));
    }

    @Test
    void ignoredCountExpandsPlaceholderAndLeavesPageTenantScoped() {
        tenantId = 2;
        doTest(m -> {
            Page<Integer> page = m.page(pageWithCount("countAllTenants"));
            assertThat(page.getTotal()).isEqualTo(4);
            assertThat(page.getRecords()).containsExactly(1, 2, 3);
        });
    }

    private Page<Integer> pageWithCount(String countId) {
        Page<Integer> page = new Page<>();
        page.setCountId(countId);
        return page;
    }

    @Override
    protected List<Interceptor> interceptors() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new ReplacePlaceholderInnerInterceptor());
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(() -> new LongValue(tenantId)));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        interceptor.addInnerInterceptor(new InnerInterceptor() {

            @Override
            public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
                BoundSql sql = sh.getBoundSql();
                if (PluginUtils.mpStatementHandler(sh).mappedStatement().getId().endsWith(".countAllTenants")) {
                    assertThat(sql.getAdditionalParameter("_MP_TENANT_LINE_ALREADY_PARSED")).isEqualTo(false);
                    assertThat(sql.getSql()).doesNotContain("tenant_id");
                } else {
                    assertThat(sql.getSql()).containsOnlyOnce("tenant_id = " + tenantId);
                }
            }
        });
        return List.of(interceptor);
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_pagination_count_item",
                "CREATE TABLE zz_pagination_count_item (id INT PRIMARY KEY, tenant_id INT NOT NULL)");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_pagination_count_item VALUES (1, 2), (2, 2), (3, 2), (4, 3)";
    }

    @CacheNamespace
    interface PaginationCountMapper extends BaseMapper<PaginationCountItem> {

        @Select("SELECT id FROM zz_pagination_count_item ORDER BY id")
        Page<Integer> page(Page<Integer> page);

        @Select("SELECT COUNT(*) FROM zz_pagination_count_item")
        long countItems();

        @InterceptorIgnore(tenantLine = "true")
        @Select("SELECT COUNT({@zz_pagination_count_item-tenantId}) FROM zz_pagination_count_item")
        long countAllTenants();
    }

    @TableName("zz_pagination_count_item")
    static class PaginationCountItem {

        private Integer id;
        private Integer tenantId;
    }
}

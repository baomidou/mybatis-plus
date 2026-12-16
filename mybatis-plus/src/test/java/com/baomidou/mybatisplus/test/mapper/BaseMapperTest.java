package com.baomidou.mybatisplus.test.mapper;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.mapping.StatementType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class BaseMapperTest extends DbTestSupport<BaseMapperTest.RecordMapper> {

    @Test
    void shouldReturnEmptyPageWhenNoRowsMatch() {
        doTest(mapper -> {
            Page<MapperRecord> page = new Page<>();
            IPage<MapperRecord> result = mapper.selectPage(page, Wrappers.<MapperRecord>query().eq("name", "missing"));
            assertThat(result).isSameAs(page);
            assertThat(result.getTotal()).isZero();
            assertThat(result.getPages()).isZero();
            assertThat(result.getRecords()).isEmpty();
            assertThat(result.getCurrent()).isEqualTo(1L);
            assertThat(result.getSize()).isEqualTo(10L);
        });
    }

    @Test
    void shouldDeleteByIdWithEntity() {
        MapperRecord record = new MapperRecord();
        record.setId(1L);
        doTestAutoCommit(mapper -> assertThat(mapper.deleteById(record)).isEqualTo(1));
        assertThat(jdbcTemplate.queryForList("SELECT id FROM zz_mapper_crud ORDER BY id", Long.class))
                .containsExactly(2L);
    }

    @Test
    void shouldBindOnePlaceholderPerInValue() {
        var wrapper = Wrappers.<MapperRecord>lambdaQuery().in(MapperRecord::getName, List.of("match", "missing"));
        assertThat(wrapper.getTargetSql()).isEqualTo("(name IN (?,?))");
        doTest(mapper -> assertThat(mapper.selectList(wrapper)).extracting(MapperRecord::getId).containsExactly(1L));
        assertThat(Wrappers.<MapperRecord>lambdaQuery().in(MapperRecord::getName, List.of("match")).getTargetSql())
                .isEqualTo("(name IN (?))");
        assertThat(Wrappers.<MapperRecord>lambdaQuery().in(MapperRecord::getName, List.of()).getTargetSql())
                .isEqualTo("(name IN ())");
    }

    @Test
    void shouldMapCallableStatementResult() {
        doTest(mapper -> assertThat(mapper.callScalar()).isEqualTo("1"));
    }

    @Override
    protected List<InnerInterceptor> interceptors() {
        return List.of(new PaginationInnerInterceptor());
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_mapper_crud",
                "CREATE TABLE zz_mapper_crud (id BIGINT PRIMARY KEY, name VARCHAR(30))");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_mapper_crud (id, name) VALUES (1, 'match'), (2, 'other')";
    }

    interface RecordMapper extends BaseMapper<MapperRecord> {

        @Select("call 1")
        @Options(statementType = StatementType.CALLABLE)
        String callScalar();
    }

    @Data
    @TableName("zz_mapper_crud")
    static class MapperRecord {

        private Long id;
        private String name;
    }
}

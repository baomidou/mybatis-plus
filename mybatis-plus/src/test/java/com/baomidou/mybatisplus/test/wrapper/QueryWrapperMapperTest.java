package com.baomidou.mybatisplus.test.wrapper;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class QueryWrapperMapperTest extends DbTestSupport<QueryWrapperMapperTest.LogicalMapper> {

    @Test
    void entityConditionsCombineWithExplicitConditions() {
        doTest(mapper -> {
            assertThat(mapper.selectList(new QueryWrapper<LogicalRow>().orderByAsc("`desc`")))
                    .extracting(LogicalRow::getDescription).containsExactly("1", "2");
            assertThat(mapper.selectOne(new QueryWrapper<LogicalRow>().orderByAsc("`desc`").last("limit 1")).getName())
                    .isEqualTo("first");
            LogicalRow condition = new LogicalRow();
            condition.setName("first");
            condition.setDescription("1");
            assertThat(mapper.selectList(new QueryWrapper<>(condition))).extracting(LogicalRow::getName)
                    .containsExactly("first");
            assertThat(mapper.selectList(new QueryWrapper<>(condition).eq("name", "second"))).isEmpty();

            try (var session = sqlSessionFactory.openSession()) {
                PhysicalMapper physical = session.getMapper(PhysicalMapper.class);
                assertThat(
                        physical.selectList(
                                new QueryWrapper<PhysicalRow>().in("id", List.of(30L, 31L)).orderByAsc("id")))
                        .extracting(PhysicalRow::getId).containsExactly(30L, 31L);
                assertThat(
                        physical.selectOne(
                                new QueryWrapper<PhysicalRow>().in("id", List.of(30L, 31L)).orderByAsc("id")
                                        .last("limit 1"))
                                .getId())
                        .isEqualTo(30L);
                PhysicalRow physicalCondition = new PhysicalRow();
                physicalCondition.setId(30L);
                physicalCondition.setName("first");
                assertThat(physical.selectList(new QueryWrapper<>(physicalCondition))).hasSize(1);
                physicalCondition.setName("second");
                assertThat(physical.selectList(new QueryWrapper<>(physicalCondition))).isEmpty();
            }
        });
    }

    @Test
    void emptyWrapperDeletesLogicalAndPhysicalRows() {
        doTestAutoCommit(mapper -> {
            assertThat(mapper.delete(new QueryWrapper<>())).isEqualTo(2);
            assertThat(mapper.selectCount(new QueryWrapper<>())).isZero();
        });
        assertThat(
                jdbcTemplate.queryForObject("select count(*) from zz_wrapper_logical where deleted = 1", Integer.class))
                .isEqualTo(2);
        try (var session = sqlSessionFactory.openSession()) {
            assertThat(session.getMapper(PhysicalMapper.class).delete(new QueryWrapper<>())).isEqualTo(2);
            session.commit();
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from zz_wrapper_physical", Integer.class)).isZero();
    }

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(PhysicalMapper.class);
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "drop table if exists zz_wrapper_logical", "drop table if exists zz_wrapper_physical",
                "create table zz_wrapper_logical (id bigint primary key, name varchar(30), `desc` varchar(30), deleted integer default 0)",
                "create table zz_wrapper_physical (id bigint primary key, name varchar(30))");
    }

    @Override
    protected String tableDataSql() {
        return "insert into zz_wrapper_logical values (1, 'first', '1', 0), (2, 'second', '2', 0);"
                + "insert into zz_wrapper_physical values (30, 'first'), (31, 'second')";
    }

    interface LogicalMapper extends BaseMapper<LogicalRow> {
    }

    interface PhysicalMapper extends BaseMapper<PhysicalRow> {
    }

    @Data
    @TableName("zz_wrapper_logical")
    static class LogicalRow {

        private Long id;
        private String name;
        @TableField("`desc`")
        private String description;
        @TableLogic
        private Integer deleted;
    }

    @Data
    @TableName("zz_wrapper_physical")
    static class PhysicalRow {

        private Long id;
        private String name;
    }
}

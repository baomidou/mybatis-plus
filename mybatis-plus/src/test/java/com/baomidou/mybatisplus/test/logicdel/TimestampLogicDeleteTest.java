package com.baomidou.mybatisplus.test.logicdel;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class TimestampLogicDeleteTest extends DbTestSupport<TimestampLogicDeleteTest.TimestampMapper> {

    @Test
    void shouldMarkDeletedWithCurrentTimestamp() {
        TimestampEntity entity = new TimestampEntity();
        entity.setName("LogicDelete4Date");

        doTestAutoCommit(mapper -> {
            assertThat(mapper.insert(entity)).isEqualTo(1);
            assertThat(entity.getId()).isNotNull();
            assertThat(entity.getDeletedAt()).isNull();
            assertThat(mapper.deleteById(entity.getId())).isEqualTo(1);
            assertThat(mapper.selectById(entity.getId())).isNull();
        });

        Timestamp deletedAt = jdbcTemplate.queryForObject(
                "select deleted_at from zz_timestamp_logic_delete where id = ?", Timestamp.class, entity.getId());
        assertThat(deletedAt).isNotNull();
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "drop table if exists zz_timestamp_logic_delete",
                "create table zz_timestamp_logic_delete (id bigint primary key, name varchar(30), deleted_at timestamp)");
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig config = super.globalConfig();
        config.getDbConfig().setLogicDeleteValue("NOW()").setLogicNotDeleteValue("NULL").setIdType(IdType.ASSIGN_ID);
        return config;
    }

    interface TimestampMapper extends BaseMapper<TimestampEntity> {
    }

    @Data
    @TableName("zz_timestamp_logic_delete")
    static class TimestampEntity {

        private Long id;
        private String name;

        @TableLogic
        private Date deletedAt;
    }
}

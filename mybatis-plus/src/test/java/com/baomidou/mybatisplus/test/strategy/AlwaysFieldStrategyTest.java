package com.baomidou.mybatisplus.test.strategy;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.baomidou.mybatisplus.test.h2.H2MetaObjectHandler;
import lombok.Data;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class AlwaysFieldStrategyTest extends DbTestSupport<AlwaysFieldStrategyTest.StrategyMapper> {

    @Test
    void shouldApplyAlwaysStrategyWithInsertFill() {
        doTestAutoCommit(mapper -> {
            StrategyEntity inserted = new StrategyEntity();
            inserted.setId(1L);
            inserted.setName("userStrategy");
            inserted.setDescription("updateStrategy=ALWAYS");
            assertThat(mapper.insert(inserted)).isEqualTo(1);
            assertThat(mapper.selectById(1L).getTestType()).isEqualTo(3);

            StrategyEntity condition = new StrategyEntity();
            condition.setDescription("updateStrategy=ALWAYS");
            condition.setTestType(3);
            assertThat(mapper.selectCount(new QueryWrapper<>(condition))).isZero();
            condition.setName("userStrategy");
            assertThat(mapper.selectCount(new QueryWrapper<>(condition))).isOne();

            StrategyEntity update = new StrategyEntity();
            update.setId(1L);
            update.setName("update");
            assertThat(mapper.updateById(update)).isEqualTo(1);

            StrategyEntity selected = mapper.selectById(1L);
            assertThat(selected.getName()).isEqualTo("update");
            assertThat(selected.getDescription()).isNull();
            assertThat(selected.getTestType()).isNull();
        });
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig config = super.globalConfig();
        config.setMetaObjectHandler(new H2MetaObjectHandler());
        return config;
    }

    @Override
    protected List<String> tableSql() {
        return List.of("DROP TABLE IF EXISTS zz_always_strategy", """
                CREATE TABLE zz_always_strategy (
                    id BIGINT PRIMARY KEY,
                    name VARCHAR(30),
                    test_type INTEGER,
                    description VARCHAR(30)
                )
                """);
    }

    interface StrategyMapper extends BaseMapper<StrategyEntity> {
    }

    @Data
    @TableName("zz_always_strategy")
    static class StrategyEntity {

        private Long id;

        @TableField(whereStrategy = FieldStrategy.ALWAYS)
        private String name;

        @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.ALWAYS)
        private Integer testType;

        @TableField(updateStrategy = FieldStrategy.ALWAYS)
        private String description;
    }
}

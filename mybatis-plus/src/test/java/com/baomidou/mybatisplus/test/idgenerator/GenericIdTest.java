package com.baomidou.mybatisplus.test.idgenerator;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 泛型主键回归测试，参见 I171CQ。 */
@Tag("integration")
class GenericIdTest extends DbTestSupport<GenericIdTest.LongMapper> {

    @Test
    void shouldResolveGenericIdForLongAndStringEntities() {
        try (SqlSession session = sqlSession(null)) {
            LongMapper longMapper = session.getMapper(LongMapper.class);
            StringMapper stringMapper = session.getMapper(StringMapper.class);

            LongEntity longEntity = new LongEntity();
            longEntity.setName("zzGenericLong");
            assertThat(longMapper.insert(longEntity)).isEqualTo(1);
            assertThat(longEntity.getId()).isNotNull().isPositive();
            assertThat(longMapper.selectById(longEntity.getId()).getName()).isEqualTo("zzGenericLong");

            StringEntity stringEntity = new StringEntity();
            stringEntity.setName("zzGenericString");
            assertThat(stringMapper.insert(stringEntity)).isEqualTo(1);
            assertThat(stringEntity.getId()).isNotBlank();
            assertThat(Long.parseLong(stringEntity.getId())).isPositive();
            assertThat(stringMapper.selectById(stringEntity.getId()).getName()).isEqualTo("zzGenericString");

            StringEntity second = new StringEntity();
            second.setName("zzGenericString2");
            assertThat(stringMapper.insert(second)).isEqualTo(1);
            assertThat(second.getId()).isNotEqualTo(stringEntity.getId());

            assertThat(stringMapper.deleteById(stringEntity)).isEqualTo(1);
            assertThat(stringMapper.selectById(stringEntity.getId())).isNull();
            assertThat(stringMapper.deleteById(second)).isEqualTo(1);
            assertThat(longMapper.deleteById(longEntity)).isEqualTo(1);
            assertThat(longMapper.selectById(longEntity.getId())).isNull();
            assertThat(longMapper.deleteById(987654321L)).isZero();
        }
    }

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(StringMapper.class);
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_generic_id_long", "DROP TABLE IF EXISTS zz_generic_id_string",
                "CREATE TABLE zz_generic_id_long (id BIGINT PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE zz_generic_id_string (id VARCHAR(30) PRIMARY KEY, name VARCHAR(30))");
    }

    interface LongMapper extends BaseMapper<LongEntity> {
    }

    interface StringMapper extends BaseMapper<StringEntity> {
    }

    @Data
    static class GenericEntity<ID extends Serializable> {

        @TableId(type = IdType.ASSIGN_ID)
        private ID id;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("zz_generic_id_long")
    static class LongEntity extends GenericEntity<Long> {

        private String name;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("zz_generic_id_string")
    static class StringEntity extends GenericEntity<String> {

        private String name;
    }
}

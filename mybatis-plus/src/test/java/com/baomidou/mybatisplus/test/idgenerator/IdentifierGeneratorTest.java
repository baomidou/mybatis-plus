package com.baomidou.mybatisplus.test.idgenerator;

import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.baomidou.mybatisplus.test.idgenerator.mapper.*;
import com.baomidou.mybatisplus.test.idgenerator.model.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class IdentifierGeneratorTest extends DbTestSupport<LongIdGeneratorMapper> {

    @Test
    void shouldGenerateAndConvertCustomIds() {
        try (var session = sqlSession(null)) {
            var longIdGeneratorMapper = session.getMapper(LongIdGeneratorMapper.class);
            var integerIdGeneratorMapper = session.getMapper(IntegerIdGeneratorMapper.class);
            var stringIdGeneratorMapper = session.getMapper(StringIdGeneratorMapper.class);
            var longStringIdGeneratorMapper = session.getMapper(LongStringIdGeneratorMapper.class);
            var integerStringIdGeneratorMapper = session.getMapper(IntegerStringIdGeneratorMapper.class);
            var bigDecimalIdGeneratorMapper = session.getMapper(BigDecimalIdGeneratorMapper.class);
            var bigIntegerIdGeneratorMapper = session.getMapper(BigIntegerIdGeneratorMapper.class);
            LongIdGeneratorModel longIdGeneratorModel1 = new LongIdGeneratorModel("旺仔");
            longIdGeneratorMapper.insert(longIdGeneratorModel1);
            assertThat(longIdGeneratorModel1.getId()).isEqualTo(666L);
            LongIdGeneratorModel longIdGeneratorModel2 = new LongIdGeneratorModel("靓仔");
            longIdGeneratorMapper.insert(longIdGeneratorModel2);
            assertThat(longIdGeneratorModel2.getId()).isEqualTo(777L);

            IntegerIdGeneratorModel integerIdGeneratorModel1 = new IntegerIdGeneratorModel("旺仔");
            integerIdGeneratorMapper.insert(integerIdGeneratorModel1);
            assertThat(integerIdGeneratorModel1.getId()).isEqualTo(666);
            IntegerIdGeneratorModel integerIdGeneratorModel2 = new IntegerIdGeneratorModel("靓仔");
            integerIdGeneratorMapper.insert(integerIdGeneratorModel2);
            assertThat(integerIdGeneratorModel2.getId()).isEqualTo(777);

            StringIdGeneratorModel stringIdGeneratorModel1 = new StringIdGeneratorModel("旺仔");
            stringIdGeneratorMapper.insert(stringIdGeneratorModel1);
            assertThat(stringIdGeneratorModel1.getId()).isEqualTo("66666666666");
            StringIdGeneratorModel stringIdGeneratorModel2 = new StringIdGeneratorModel("靓仔");
            stringIdGeneratorMapper.insert(stringIdGeneratorModel2);
            assertThat(stringIdGeneratorModel2.getId()).isEqualTo("77777777777");

            LongStringIdGeneratorModel longStringIdGeneratorModel1 = new LongStringIdGeneratorModel("旺仔");
            longStringIdGeneratorMapper.insert(longStringIdGeneratorModel1);
            assertThat(longStringIdGeneratorModel1.getId()).isEqualTo("666");
            LongStringIdGeneratorModel longStringIdGeneratorModel2 = new LongStringIdGeneratorModel("靓仔");
            longStringIdGeneratorMapper.insert(longStringIdGeneratorModel2);
            assertThat(longStringIdGeneratorModel2.getId()).isEqualTo("777");

            IntegerStringIdGeneratorModel integerStringIdGeneratorModel1 = new IntegerStringIdGeneratorModel("旺仔");
            integerStringIdGeneratorMapper.insert(integerStringIdGeneratorModel1);
            assertThat(integerStringIdGeneratorModel1.getId()).isEqualTo("666");
            IntegerStringIdGeneratorModel integerStringIdGeneratorModel2 = new IntegerStringIdGeneratorModel("靓仔");
            integerStringIdGeneratorMapper.insert(integerStringIdGeneratorModel2);
            assertThat(integerStringIdGeneratorModel2.getId()).isEqualTo("777");

            BigDecimalIdGeneratorModel bigDecimalIdGeneratorModel = new BigDecimalIdGeneratorModel("测试");
            assertThat(bigDecimalIdGeneratorMapper.insert(bigDecimalIdGeneratorModel)).isEqualTo(1);
            assertThat(bigDecimalIdGeneratorModel.getId()).isEqualByComparingTo("1");
            assertThat(bigDecimalIdGeneratorMapper.deleteById(bigDecimalIdGeneratorModel)).isEqualTo(1);

            BigIntegerIdGeneratorModel bigIntegerIdGeneratorModel = new BigIntegerIdGeneratorModel("测试");
            assertThat(bigIntegerIdGeneratorMapper.insert(bigIntegerIdGeneratorModel)).isEqualTo(1);
            assertThat(bigIntegerIdGeneratorModel.getId()).isEqualTo(BigInteger.ONE);
            assertThat(bigIntegerIdGeneratorMapper.deleteById(bigIntegerIdGeneratorModel)).isEqualTo(1);
        }
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig config = super.globalConfig();
        config.setIdentifierGenerator(new CustomIdGenerator());
        return config;
    }

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(
                IntegerIdGeneratorMapper.class, StringIdGeneratorMapper.class, LongStringIdGeneratorMapper.class,
                IntegerStringIdGeneratorMapper.class, BigDecimalIdGeneratorMapper.class,
                BigIntegerIdGeneratorMapper.class);
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS t_id_generator_long", "DROP TABLE IF EXISTS t_id_generator_int",
                "DROP TABLE IF EXISTS t_id_generator_string", "DROP TABLE IF EXISTS t_id_generator_long_string",
                "DROP TABLE IF EXISTS t_id_generator_int_string", "DROP TABLE IF EXISTS t_id_generator_bigdecimal",
                "DROP TABLE IF EXISTS t_id_generator_biginteger",
                "CREATE TABLE t_id_generator_long (id BIGINT PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_int (id INT PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_string (id VARCHAR(50) PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_long_string (id VARCHAR(50) PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_int_string (id VARCHAR(50) PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_bigdecimal (id BIGINT PRIMARY KEY, name VARCHAR(30))",
                "CREATE TABLE t_id_generator_biginteger (id BIGINT PRIMARY KEY, name VARCHAR(30))");
    }
}

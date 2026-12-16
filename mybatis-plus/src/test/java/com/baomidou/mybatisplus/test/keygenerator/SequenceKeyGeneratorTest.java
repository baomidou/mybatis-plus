package com.baomidou.mybatisplus.test.keygenerator;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.incrementer.IKeyGenerator;
import com.baomidou.mybatisplus.extension.incrementer.H2KeyGenerator;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.baomidou.mybatisplus.test.keygenerator.mapper.*;
import com.baomidou.mybatisplus.test.keygenerator.model.*;
import org.apache.ibatis.executor.keygen.SelectKeyGenerator;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class SequenceKeyGeneratorTest extends DbTestSupport<KeyGeneratorMapper> {

    @Override
    protected List<Class<?>> otherMapper() {
        return List.of(
                LongKeyGeneratorMapper.class, StringKeyGeneratorMapper.class, InheritedKeySequenceMapper.class,
                IntegerKeyGeneratorMapper.class);
    }

    @Override
    protected List<String> tableSql() {
        List<String> statements = new ArrayList<>();
        for (String table : List.of(
                "zz_key_generator_default", "zz_key_generator_dialect", "zz_key_generator_string",
                "zz_key_generator_inherited", "zz_key_generator_integer")) {
            statements.add("DROP TABLE IF EXISTS " + table);
            statements.add("CREATE TABLE " + table + " (id BIGINT PRIMARY KEY, name VARCHAR(30))");
        }
        statements.add("DROP SEQUENCE IF EXISTS zz_key_generator_seq");
        statements.add("CREATE SEQUENCE zz_key_generator_seq START WITH 1 INCREMENT BY 1");
        return statements;
    }

    @Override
    protected GlobalConfig globalConfig() {
        GlobalConfig config = super.globalConfig();
        config.getDbConfig().setKeyGenerators(List.of(new H2KeyGenerator(), new IKeyGenerator() {

            @Override
            public String executeSql(String incrementerName) {
                return "select next value for " + incrementerName;
            }

            @Override
            public DbType dbType() {
                return DbType.POSTGRE_SQL;
            }
        }));
        return config;
    }

    @Test
    void shouldPopulateIdsFromSequence() {
        String keyStatement = LongKeyGeneratorMapper.class.getName() + ".insert" + SelectKeyGenerator.SELECT_KEY_SUFFIX;
        assertThat(sqlSessionFactory.getConfiguration().getMappedStatement(keyStatement).getBoundSql(null).getSql())
                .isEqualTo("select next value for zz_key_generator_seq");

        try (SqlSession session = sqlSession(null)) {
            KeyGeneratorMapper keyGeneratorMapper = session.getMapper(KeyGeneratorMapper.class);
            LongKeyGeneratorMapper longKeyGeneratorMapper = session.getMapper(LongKeyGeneratorMapper.class);
            StringKeyGeneratorMapper stringKeyGeneratorMapper = session.getMapper(StringKeyGeneratorMapper.class);
            InheritedKeySequenceMapper extendKeyGeneratorMapper = session.getMapper(InheritedKeySequenceMapper.class);
            IntegerKeyGeneratorMapper integerKeyGeneratorMapper = session.getMapper(IntegerKeyGeneratorMapper.class);
            KeyGeneratorModel keyGeneratorModel = new KeyGeneratorModel();
            keyGeneratorModel.setName("我举起了咩咩");
            assertThat(keyGeneratorMapper.insert(keyGeneratorModel)).isEqualTo(1);
            assertThat(keyGeneratorModel.getUid()).isEqualTo(1L);

            LongKeyGeneratorModel longKeyGeneratorModel = new LongKeyGeneratorModel();
            longKeyGeneratorModel.setName("我举起了个栗子");
            assertThat(longKeyGeneratorMapper.insert(longKeyGeneratorModel)).isEqualTo(1);
            assertThat(longKeyGeneratorModel.getId()).isEqualTo(2L);

            StringKeyGeneratorModel stringKeyGeneratorModel = new StringKeyGeneratorModel();
            stringKeyGeneratorModel.setName("我举起了个锤子");
            assertThat(stringKeyGeneratorMapper.insert(stringKeyGeneratorModel)).isEqualTo(1);
            assertThat(stringKeyGeneratorModel.getId()).isEqualTo("3");

            InheritedKeySequenceModel extendKeyGeneratorModel = new InheritedKeySequenceModel();
            extendKeyGeneratorModel.setName("我举起了句号");
            assertThat(extendKeyGeneratorMapper.insert(extendKeyGeneratorModel)).isEqualTo(1);
            assertThat(extendKeyGeneratorModel.getUid()).isEqualTo(4L);

            IntegerKeyGeneratorModel integerKeyGeneratorModel = new IntegerKeyGeneratorModel();
            integerKeyGeneratorModel.setName("我举起了K神");
            assertThat(integerKeyGeneratorMapper.insert(integerKeyGeneratorModel)).isEqualTo(1);
            assertThat(integerKeyGeneratorModel.getUid()).isEqualTo(5);
        }
    }

}

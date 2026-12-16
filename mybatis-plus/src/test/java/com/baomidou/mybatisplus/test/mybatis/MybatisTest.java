package com.baomidou.mybatisplus.test.mybatis;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.handlers.MybatisEnumTypeHandler;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.MybatisBatchUtils;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.Reader;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 原生Mybatis测试
 *
 * @author nieqiurong 2019/2/27.
 */
@ExtendWith(MockitoExtension.class)
@Tag("integration")
class MybatisTest {

    private static SqlSessionFactory sqlSessionFactory;

    private static DataSource dataSource;

    @BeforeAll
    public static void init() throws IOException {
        Reader reader = Resources.getResourceAsReader("com/baomidou/mybatisplus/test/mybatis/mybatis-config.xml");
        sqlSessionFactory = new MybatisSqlSessionFactoryBuilder().build(reader);
        dataSource = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource();
        Configuration configuration = sqlSessionFactory.getConfiguration();
        TypeHandlerRegistry typeHandlerRegistry = configuration.getTypeHandlerRegistry();
        /*
         *  如果是将defaultEnumTypeHandler设置成MP的处理器,
         *  请自行注册处理非MP枚举处理类的原生枚举类型
         */
        typeHandlerRegistry.register(AgeEnum.class, MybatisEnumTypeHandler.class); //这里我举起了个栗子
        DbTestSupport.initializeDatabase(dataSource, List.of(H2User.tableSql("zz_native_mybatis_user")), null);
    }

    /** 清理固定主键，保证每个批处理用例能独立运行。 */
    @BeforeEach
    @AfterEach
    void purgeOwnRows() throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "DELETE FROM zz_native_mybatis_user WHERE test_id IN (66, 1000, 1001, 2000, 2001, 3000, 3001, "
                            + "4000, 4010, 4011, 4015, 4016, 4020, 11010, 11011)");
        }
    }

    @Test
    void shouldPerformCrudWithNativeMybatis() {
        // 名字每次换一个，count/delete 的条数才只跟自己插的两行有关（NAME 列只有 30 个字符，取 uuid 前段）
        String name = "mt-" + UUID.randomUUID().toString().substring(0, 12);
        try (SqlSession sqlSession = sqlSessionFactory.openSession(true)) {
            NativeUserMapper mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.myInsertWithNameVersion(name, 2)).isEqualTo(1);
            assertThat(mapper.insert(new NativeUser(name))).isEqualTo(1);
            assertThat(mapper.selectCount(new QueryWrapper<NativeUser>().lambda().eq(H2User::getName, name)))
                    .isEqualTo(2);
            assertThat(mapper.delete(new QueryWrapper<NativeUser>().lambda().eq(H2User::getName, name))).isEqualTo(2);
            NativeUser h2User = new NativeUser(66L, "66666", AgeEnum.THREE, 666);
            assertThat(mapper.insert(h2User)).isEqualTo(1);
            h2User.setName("7777777777");
            NativeUser user = mapper.selectById(66L);
            assertThat(user).isNotNull();
            assertThat(user.getAge()).isEqualTo(AgeEnum.THREE);
            assertThat(user.getTestType()).isNotNull();
            assertThat(mapper.updateById(new NativeUser(66L, "777777"))).isEqualTo(1);
            assertThat(mapper.deleteById(66L)).isEqualTo(1);
            assertThat(mapper.selectById(66L)).isNull();
        }
    }

    @Test
    void shouldBatchInsertWithAutoCommitFalse() {
        var userList = List.of(new NativeUser(2000L, "测试"), new NativeUser(2001L, "测试"));
        MybatisBatchUtils.execute(sqlSessionFactory, userList, NativeUserMapper.class.getName() + ".insert");
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            for (NativeUser u : userList) {
                assertThat(mapper.selectById(u.getTestId())).isNotNull();
            }
        }
    }

    @Test
    void shouldRollbackBatchOnDuplicateKeyException() {
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(1000L, "测试"), new NativeUser(1000L, "测试")),
                        NativeUserMapper.class.getName() + ".insert"))
                .isExactlyInstanceOf(PersistenceException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(1000L)).isNull();
        }
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(1001L, "测试"), new NativeUser(1001L, "测试")),
                        NativeUserMapper.class.getName() + ".insert", 1))
                .isExactlyInstanceOf(PersistenceException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(1001L)).isNotNull();
        }
    }

    @Test
    void shouldRollbackBatchOnProcessorException() {
        List<NativeUser> userList = List.of(new NativeUser(11010L, "测试"), new NativeUser(11011L, "测试"));
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, userList, NativeUserMapper.class.getName() + ".insert", parameter -> {
                            if (parameter.getTestId() == 11011L) {
                                throw new RuntimeException("出异常了");
                            }
                            return parameter;
                        }))
                .isExactlyInstanceOf(RuntimeException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(11010L)).isNull();
        }
    }

    @Test
    void shouldBatchInsertWithAutoCommitTrue() {
        var userList = List.of(new NativeUser(3000L, "测试"), new NativeUser(3001L, "测试"));
        MybatisBatchUtils.execute(sqlSessionFactory, userList, true, NativeUserMapper.class.getName() + ".insert");
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            for (NativeUser u : userList) {
                assertThat(mapper.selectById(u.getTestId())).isNotNull();
            }
        }
    }

    @Test
    void shouldRetainPartialResultsOnDuplicateKeyWithAutoCommit() {
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(4000L, "测试"), new NativeUser(4000L, "测试")), true,
                        NativeUserMapper.class.getName() + ".insert"))
                .isExactlyInstanceOf(PersistenceException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(4000L)).isNotNull();
        }
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(4020L, "测试"), new NativeUser(4020L, "测试"), 1), true,
                        NativeUserMapper.class.getName() + ".insert"))
                .isExactlyInstanceOf(PersistenceException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(4020L)).isNotNull();
        }
    }

    @Test
    void shouldRollbackBatchOnProcessorExceptionWithAutoCommit() {
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(4010L, "测试"), new NativeUser(4011L, "测试")), true,
                        NativeUserMapper.class.getName() + ".insert", parameter -> {
                            if (parameter.getTestId() == 4011L) {
                                throw new RuntimeException("出异常了");
                            }
                            return parameter;
                        }))
                .isExactlyInstanceOf(RuntimeException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(4010L)).isNull();
            assertThat(mapper.selectById(4011L)).isNull();
        }
        assertThatThrownBy(
                () -> MybatisBatchUtils.execute(
                        sqlSessionFactory, List.of(new NativeUser(4015L, "测试"), new NativeUser(4016L, "测试")), true,
                        NativeUserMapper.class.getName() + ".insert", parameter -> {
                            if (parameter.getTestId() == 4016L) {
                                throw new RuntimeException("出异常了");
                            }
                            return parameter;
                        }, 1))
                .isExactlyInstanceOf(RuntimeException.class);
        try (var sqlSession = sqlSessionFactory.openSession()) {
            var mapper = sqlSession.getMapper(NativeUserMapper.class);
            assertThat(mapper.selectById(4015L)).isNotNull();
            assertThat(mapper.selectById(4016L)).isNull();
        }
    }

    interface NativeUserMapper extends BaseMapper<NativeUser> {

        @Insert("INSERT INTO zz_native_mybatis_user (name, version) VALUES (#{name}, #{version})")
        int myInsertWithNameVersion(@Param("name") String name, @Param("version") int version);
    }

    @TableName("zz_native_mybatis_user")
    static class NativeUser extends H2User {

        NativeUser(String name) {
            super(name);
        }

        NativeUser(Long id, String name) {
            super(id, name);
        }

        NativeUser(Long id, String name, AgeEnum age, Integer testType) {
            super(id, name, age, testType);
        }

        NativeUser() {
        }
    }
}

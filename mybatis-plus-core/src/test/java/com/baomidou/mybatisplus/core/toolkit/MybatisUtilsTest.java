package com.baomidou.mybatisplus.core.toolkit;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.handlers.IJsonTypeHandler;
import com.baomidou.mybatisplus.core.override.MybatisMapperProxy;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionManager;
import org.apache.ibatis.session.defaults.DefaultSqlSession;
import org.apache.ibatis.session.defaults.DefaultSqlSessionFactory;
import org.apache.ibatis.type.StringTypeHandler;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mybatis.spring.SqlSessionTemplate;

import java.lang.reflect.Field;
import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong
 */
@Tag("unit")
public class MybatisUtilsTest {

    interface MyMapper {

    }

    record JsonRow(String ext) {
    }

    static class JsonHandler extends StringTypeHandler implements IJsonTypeHandler<String> {

        private final Field field;

        public JsonHandler(Class<?> type, Field field) {
            this.field = field;
        }

        @Override
        public String parse(String json) {
            return json;
        }

        @Override
        public String toJson(String obj) {
            return obj;
        }
    }

    @Test
    void shouldUseDefaultHandlerForUnnamedConstructorArg() {
        var fallback = new StringTypeHandler();
        var handler = MybatisUtils
                .resolveTypeHandler(JsonRow.class, null, JsonHandler.class, String.class, () -> fallback);
        assertThat(handler).isSameAs(fallback);
    }

    @Test
    void shouldResolveJsonHandlerWithPropertyField() throws NoSuchFieldException {
        var handler = MybatisUtils
                .resolveTypeHandler(JsonRow.class, "ext", JsonHandler.class, String.class, StringTypeHandler::new);
        assertThat(handler).isInstanceOf(JsonHandler.class);
        assertThat(((JsonHandler) handler).field).isEqualTo(JsonRow.class.getDeclaredField("ext"));
    }

    @Test
    void shouldGetSqlSessionFactoryFromDefaultSqlSession() {
        var configuration = getMybatisConfiguration();
        GlobalConfigUtils.getGlobalConfig(configuration).setSqlSessionFactory(Mockito.mock(SqlSessionFactory.class));
        var sqlSession = new DefaultSqlSession(configuration, Mockito.mock(Executor.class));
        var mybatisMapperProxy = new MybatisMapperProxy<>(sqlSession, MyMapper.class, new HashMap<>());
        SqlSessionFactory sqlSessionFactory = MybatisUtils.getSqlSessionFactory(mybatisMapperProxy);
        assertThat(sqlSessionFactory).isNotNull();
        assertThat(MybatisUtils.getSqlSessionFactory(sqlSession)).isNotNull();
    }

    @Test
    void shouldGetSqlSessionFactoryFromSqlSessionManager() {
        var sqlSession = SqlSessionManager.newInstance(Mockito.mock(SqlSessionFactory.class));
        var mybatisMapperProxy = new MybatisMapperProxy<>(sqlSession, MyMapper.class, new HashMap<>());
        SqlSessionFactory sqlSessionFactory = MybatisUtils.getSqlSessionFactory(mybatisMapperProxy);
        assertThat(sqlSessionFactory).isNotNull();
        assertThat(MybatisUtils.getSqlSessionFactory(sqlSession)).isNotNull();
    }

    @Test
    void shouldGetSqlSessionFactoryFromSqlSessionTemplate() {
        var sqlSession = new SqlSessionTemplate(getDefaultSqlSessionFactory());
        var mybatisMapperProxy = new MybatisMapperProxy<>(sqlSession, MyMapper.class, new HashMap<>());
        assertThat(MybatisUtils.getSqlSessionFactory(mybatisMapperProxy)).isNotNull();
        assertThat(MybatisUtils.getSqlSessionFactory(sqlSession)).isNotNull();
    }

    static class MySqlSessionTemplate extends SqlSessionTemplate {

        public MySqlSessionTemplate(SqlSessionFactory sqlSessionFactory) {
            super(sqlSessionFactory);
        }
    }

    @Test
    void shouldGetSqlSessionFactoryFromExtendedSqlSessionTemplate() {
        var sqlSession = new MySqlSessionTemplate(getDefaultSqlSessionFactory());
        var mybatisMapperProxy = new MybatisMapperProxy<>(sqlSession, MyMapper.class, new HashMap<>());
        assertThat(MybatisUtils.getSqlSessionFactory(mybatisMapperProxy)).isNotNull();
        assertThat(MybatisUtils.getSqlSessionFactory(sqlSession)).isNotNull();
    }

    private SqlSessionFactory getDefaultSqlSessionFactory() {
        return new DefaultSqlSessionFactory(getMybatisConfiguration());
    }

    private MybatisConfiguration getMybatisConfiguration() {
        MybatisConfiguration mybatisConfiguration = new MybatisConfiguration(Mockito.mock(Environment.class));
        mybatisConfiguration.addMapper(MyMapper.class);
        return mybatisConfiguration;
    }

}

package com.baomidou.mybatisplus.test.mapper.spring;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisMapperRegistry;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.override.MybatisMapperProxyFactory;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import lombok.Data;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong 2019/4/12.
 */
@SpringJUnitConfig(MybatisMapperRegistryTest.Config.class)
@DirtiesContext
@Tag("integration")
class MybatisMapperRegistryTest extends SpringDbTestSupport {

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_mapper_registry",
                "CREATE TABLE zz_mapper_registry (id BIGINT PRIMARY KEY, name VARCHAR(30))");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_mapper_registry (id, name) VALUES (1, 'parent'), (2, 'child')";
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldRegisterAndResolveMappers() throws ReflectiveOperationException {
        try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
            Configuration configuration = sqlSessionFactory.getConfiguration();
            MybatisMapperRegistry registry = (MybatisMapperRegistry) configuration.getMapperRegistry();

            assertThat(registry.hasMapper(ParentMapper.class)).isTrue();
            assertThat(registry.hasMapper(ChildMapper.class)).isTrue();
            assertThat(configuration.hasStatement(ParentMapper.class.getName() + ".selectById")).isTrue();
            assertThat(configuration.hasStatement(ChildMapper.class.getName() + ".selectById")).isTrue();
            assertThat(registry.getMapper(ParentMapper.class, sqlSession).selectById(1L))
                    .extracting(RegistryRow::getName).isEqualTo("parent");

            Field field = registry.getClass().getDeclaredField("knownMappers");
            field.setAccessible(true);
            Map<Class<?>, MybatisMapperProxyFactory<?>> knownMappers = (Map<Class<?>, MybatisMapperProxyFactory<?>>) field
                    .get(registry);
            MybatisMapperProxyFactory<?> childFactory = knownMappers.get(ChildMapper.class);
            assertThat(childFactory.getMethodCache()).isEmpty();

            assertThat(registry.getMapper(ChildMapper.class, sqlSession).selectById(2L))
                    .extracting(RegistryRow::getName).isEqualTo("child");
            assertThat(childFactory.getMethodCache()).isNotEmpty();
        }
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @Import(SpringDbTestSupport.DatabaseConfig.class)
    @MapperScan(basePackageClasses = MybatisMapperRegistryTest.class, annotationClass = RegistryMapper.class)
    static class Config {

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            return factory.getObject();
        }
    }

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface RegistryMapper {
    }

    @RegistryMapper
    interface ParentMapper extends BaseMapper<RegistryRow> {
    }

    @RegistryMapper
    interface ChildMapper extends ParentMapper {
    }

    @Data
    @TableName("zz_mapper_registry")
    static class RegistryRow {

        private Long id;
        private String name;
    }
}

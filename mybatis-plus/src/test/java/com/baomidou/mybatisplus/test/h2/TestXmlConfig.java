package com.baomidou.mybatisplus.test.h2;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.reflection.ExampleObjectFactory;
import lombok.Data;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 测试XML配置
 * 
 * @author nieqiurong 2018/8/14 13:30.
 */
@SpringJUnitConfig(TestXmlConfig.Config.class)
@Tag("integration")
class TestXmlConfig extends SpringDbTestSupport {

    @Autowired
    private XmlConfigMapper mapper;

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_xml_config_user",
                "CREATE TABLE zz_xml_config_user (id BIGINT PRIMARY KEY, user_name VARCHAR(30))");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_xml_config_user (id, user_name) VALUES (1, 'Tom')";
    }

    @Test
    void shouldLoadUserFromXmlConfig() {
        assertThat(sqlSessionFactory.getConfiguration().getObjectFactory()).isInstanceOf(ExampleObjectFactory.class);
        assertThat(mapper.selectById(1L)).extracting(XmlConfigUser::getUserName).isEqualTo("Tom");
    }

    @Configuration(proxyBeanMethods = false)
    @Import(SpringDbTestSupport.DatabaseConfig.class)
    static class Config {

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setConfigLocation(new ClassPathResource("mybatis-config-object-factory.xml"));
            return factory.getObject();
        }

        @Bean
        MapperFactoryBean<XmlConfigMapper> xmlConfigMapper(SqlSessionFactory sqlSessionFactory) {
            MapperFactoryBean<XmlConfigMapper> mapper = new MapperFactoryBean<>(XmlConfigMapper.class);
            mapper.setSqlSessionFactory(sqlSessionFactory);
            return mapper;
        }
    }

    interface XmlConfigMapper extends BaseMapper<XmlConfigUser> {
    }

    @Data
    @TableName("zz_xml_config_user")
    static class XmlConfigUser {

        private Long id;
        private String userName;
    }
}

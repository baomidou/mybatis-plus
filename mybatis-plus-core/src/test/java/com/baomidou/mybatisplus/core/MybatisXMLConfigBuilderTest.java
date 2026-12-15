package com.baomidou.mybatisplus.core;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import lombok.Data;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-06-15
 */
@Tag("unit")
class MybatisXMLConfigBuilderTest {

    @Test
    void parse() throws IOException {
        ResourceLoader loader = new DefaultResourceLoader();
        Resource resource = loader.getResource("classpath:/MybatisXMLConfigBuilderTest.xml");
        MybatisXMLConfigBuilder builder = new MybatisXMLConfigBuilder(resource.getInputStream(), null);
        Configuration configuration = builder.parse();
        assertThat(configuration).isInstanceOf(MybatisConfiguration.class);
        assertThat(
                configuration.getMappedStatement(
                        "com.baomidou.mybatisplus.core.MybatisXMLConfigBuilderTest$EntityMapper.selectCount"))
                .isNotNull();
    }

    @Test
    void disablesGeneratedShortKeys() {
        StringReader xml = configXml("<settings><setting name='useGeneratedShortKey' value='false'/></settings>");
        MybatisConfiguration configuration = (MybatisConfiguration) new MybatisXMLConfigBuilder(xml).parse();
        assertThat(configuration.isUseGeneratedShortKey()).isFalse();
    }

    @Test
    void parsesStandardSettingsWithCustomConfiguration() {
        StringReader xml = configXml("<settings><setting name='cacheEnabled' value='false'/></settings>");
        Configuration configuration = new MybatisXMLConfigBuilder(CustomConfiguration.class, xml, null, null).parse();
        assertThat(configuration).isInstanceOf(CustomConfiguration.class);
        assertThat(configuration.isCacheEnabled()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"resource", "url"})
    void preservesXmlSelectByIdWithAutoResultMap(String attribute) throws IOException {
        String namespace = MybatisXMLMapperBuilderTest.AutoResultMapper.class.getName();
        String resource = namespace.replace('.', '/') + ".xml";
        String location = "url".equals(attribute) ? Resources.getResourceURL(resource).toExternalForm() : resource;
        StringReader xml = configXml(
                "<mappers><mapper %s=\"%s\"/></mappers>".formatted(attribute, location.replace("&", "&amp;")));
        Configuration configuration = new MybatisXMLConfigBuilder(xml).parse();

        MappedStatement selectById = configuration.getMappedStatement(namespace + ".selectById", false);
        BoundSql sql = selectById.getBoundSql(1L);
        assertThat(sql.getSql()).contains("AND name = 'xml'");
        assertThat(sql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("id");
        assertThat(selectById.getResultMaps())
                .containsExactly(configuration.getResultMap(namespace + ".mybatis-plus_AutoResultEntity"));
    }

    private static StringReader configXml(String content) {
        return new StringReader("""
                <!DOCTYPE configuration PUBLIC "-//mybatis.org//DTD Config 3.0//EN"
                    "https://mybatis.org/dtd/mybatis-3-config.dtd">
                <configuration>%s</configuration>
                """.formatted(content));
    }

    static class CustomConfiguration extends Configuration {
    }

    interface EntityMapper extends BaseMapper<Entity> {

    }

    @Data
    @TableName(autoResultMap = true)
    static class Entity {

        private Long id;
        private String name;
    }
}

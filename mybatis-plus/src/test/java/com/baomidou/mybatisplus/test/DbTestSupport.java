package com.baomidou.mybatisplus.test;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.MybatisXMLMapperBuilder;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.ExceptionUtils;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.logging.slf4j.Slf4jImpl;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.TransactionFactory;
import org.apache.ibatis.transaction.managed.ManagedTransactionFactory;
import org.apache.ibatis.type.TypeReference;
import org.h2.Driver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Statement;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import javax.sql.DataSource;

/**
 * Mapper 测试的 H2 基类：按泛型参数装配 SqlSessionFactory、建表、灌数据，再给子类 doTest 系列的 会话包装。它自己没有用例，所以不叫 {@code *Test}；泛型实参就是子类的 Mapper
 * 接口。
 *
 * @author miemie
 * @since 2020-06-23
 */
public abstract class DbTestSupport<T> extends TypeReference<T> {

    protected SqlSessionFactory sqlSessionFactory;
    protected Class<T> mapper;
    protected JdbcTemplate jdbcTemplate;

    @SuppressWarnings("unchecked")
    public DbTestSupport() {
        DataSource ds = h2DataSource();
        List<String> tableSql = tableSql();
        String tableDataSql = tableDataSql();
        String mapperXml = mapperXml();
        GlobalConfig globalConfig = globalConfig();
        List<InnerInterceptor> interceptors = interceptors();
        Consumer<Configuration> consumer = consumer();
        mapper = (Class<T>) getRawType();

        jdbcTemplate = new JdbcTemplate(ds);
        initializeDatabase(ds, tableSql, tableDataSql);
        MybatisSqlSessionFactoryBuilder builder = new MybatisSqlSessionFactoryBuilder();
        Environment environment = new Environment("test", transactionFactory(), ds);
        MybatisConfiguration configuration = new MybatisConfiguration(environment);
        if (consumer != null) {
            consumer.accept(configuration);
        }
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        configuration.setLogImpl(Slf4jImpl.class);
        if (StringUtils.isNotBlank(mapperXml)) {
            try (InputStream inputStream = Resources.getResourceAsStream(mapperXml)) {
                MybatisXMLMapperBuilder xmlMapperBuilder = new MybatisXMLMapperBuilder(inputStream, configuration,
                        mapperXml, configuration.getSqlFragments());
                xmlMapperBuilder.parse();
            } catch (IOException e) {
                throw ExceptionUtils.mpe(e);
            }
        }
        configuration.addMapper(mapper);
        otherMapper().forEach(configuration::addMapper);

        if (!interceptors.isEmpty()) {
            MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
            interceptors.forEach(interceptor::addInnerInterceptor);
            configuration.addInterceptor(interceptor);
        }
        sqlSessionFactory = builder.build(configuration);
    }

    public static void initializeDatabase(DataSource dataSource, List<String> tableSql, String tableDataSql) {
        if (CollectionUtils.isEmpty(tableSql) && StringUtils.isBlank(tableDataSql)) {
            return;
        }
        DatabasePopulatorUtils.execute(connection -> {
            try (Statement statement = connection.createStatement()) {
                if (CollectionUtils.isNotEmpty(tableSql)) {
                    for (String sql : tableSql) {
                        if (StringUtils.isNotBlank(sql)) {
                            statement.execute(sql);
                        }
                    }
                }
                if (StringUtils.isNotBlank(tableDataSql)) {
                    statement.execute(tableDataSql);
                }
            }
        }, dataSource);
    }

    static DataSource h2DataSource() {
        SimpleDriverDataSource dataSource = new SimpleDriverDataSource();
        dataSource.setDriver(new Driver());
        dataSource.setUrl("jdbc:h2:mem:test;MODE=mysql;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        dataSource.setUsername("sa");
        dataSource.setPassword("");
        return dataSource;
    }

    protected SqlSession sqlSession(ExecutorType type) {
        return sqlSessionFactory.openSession(type);
    }

    protected void doTest(Consumer<T> consumer) {
        try (SqlSession sqlSession = sqlSession(null)) {
            doTest(sqlSession, consumer);
        }
    }

    protected void doTestAutoCommit(Consumer<T> consumer) {
        doTestAutoCommitWithExecutor(null, consumer);
    }

    /**
     * 使用指定执行器运行 Mapper 操作，成功后提交，并关闭会话。
     */
    protected void doTestAutoCommitWithExecutor(ExecutorType type, Consumer<T> consumer) {
        try (SqlSession sqlSession = sqlSession(type)) {
            doTestAutoCommit(sqlSession, consumer);
        }
    }

    protected void doTest(SqlSession sqlSession, Consumer<T> consumer) {
        doMapper(sqlSession, false, consumer);
    }

    protected void doTestAutoCommit(SqlSession sqlSession, Consumer<T> consumer) {
        doMapper(sqlSession, true, consumer);
    }

    protected void doMapper(SqlSession sqlSession, boolean commit, Consumer<T> consumer) {
        T t = sqlSession.getMapper(mapper);
        consumer.accept(t);
        if (commit) {
            sqlSession.commit();
        } else {
            sqlSession.rollback();
        }
    }

    protected List<String> tableSql() {
        return null;
    }

    protected String tableDataSql() {
        return null;
    }

    protected String mapperXml() {
        String path = getClass().getName().replace('.', '/') + ".xml";
        return getClass().getResource("/" + path) != null ? path : null;
    }

    protected TransactionFactory transactionFactory() {
        return new ManagedTransactionFactory();
    }

    protected List<InnerInterceptor> interceptors() {
        return List.of();
    }

    protected GlobalConfig globalConfig() {
        return GlobalConfigUtils.defaults();
    }

    protected Consumer<Configuration> consumer() {
        return null;
    }

    protected List<Class<?>> otherMapper() {
        return Collections.emptyList();
    }
}

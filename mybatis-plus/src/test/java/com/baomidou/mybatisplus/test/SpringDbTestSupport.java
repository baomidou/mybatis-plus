package com.baomidou.mybatisplus.test;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.List;
import javax.sql.DataSource;

/**
 * 为需要 Spring 事务或容器的测试提供数据库初始化和 JDBC 访问。
 */
public abstract class SpringDbTestSupport {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @BeforeTransaction
    public final void createTablesBeforeTransaction() {
        DbTestSupport.initializeDatabase(dataSource, tableSql(), null);
    }

    @BeforeEach
    final void initializeTestDatabase() {
        DbTestSupport
                .initializeDatabase(dataSource, TestTransaction.isActive() ? List.of() : tableSql(), tableDataSql());
    }

    protected List<String> tableSql() {
        return List.of();
    }

    protected String tableDataSql() {
        return null;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    public static class DatabaseConfig {

        @Bean
        DataSource dataSource() {
            return DbTestSupport.h2DataSource();
        }

        @Bean
        DataSourceTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}

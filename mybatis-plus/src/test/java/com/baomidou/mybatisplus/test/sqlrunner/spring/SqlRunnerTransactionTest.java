package com.baomidou.mybatisplus.test.sqlrunner.spring;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.baomidou.mybatisplus.spring.toolkit.SqlRunner;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import lombok.Data;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(SqlRunnerTransactionTest.Config.class)
@Tag("integration")
class SqlRunnerTransactionTest extends SpringDbTestSupport {

    @Autowired
    private TransactionService service;

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_sql_runner_transaction",
                "CREATE TABLE zz_sql_runner_transaction (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(30), age INT)");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_sql_runner_transaction (name, age) VALUES "
                + "('Tom', 1), ('Jerry', 1), ('student', 1), ('test1', 1), ('test2', 1), ('test3', 1)";
    }

    @Test
    void shouldSelectCountWithSqlRunner() {
        assertThat(SqlRunner.db().selectCount("select count(1) from zz_sql_runner_transaction")).isEqualTo(6);
        assertThat(SqlRunner.db().selectCount("select count(1) from zz_sql_runner_transaction where id > {0}", 0))
                .isEqualTo(6);
        assertThat(SqlRunner.db(TransactionRecord.class).selectCount("select count(1) from zz_sql_runner_transaction"))
                .isEqualTo(6);
        assertThat(
                SqlRunner.db(TransactionRecord.class)
                        .selectCount("select count(1) from zz_sql_runner_transaction where id > {0}", 0))
                .isEqualTo(6);
    }

    @Test
    @Transactional
    void shouldInsertWithSqlRunner() {
        assertThat(
                SqlRunner.db().insert("INSERT INTO zz_sql_runner_transaction (name, age) VALUES ({0}, {1})", "测试学生", 2))
                .isTrue();
        assertThat(
                SqlRunner.db(TransactionRecord.class)
                        .insert("INSERT INTO zz_sql_runner_transaction (name, age) VALUES ({0}, {1})", "测试学生2", 3))
                .isTrue();
    }

    @Test
    void shouldRollbackWithSqlRunnerTransactional() {
        assertThatThrownBy(service::insertAndFail).isInstanceOf(MybatisPlusException.class).hasMessage("测试普通插入事务回滚");
        assertThat(
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM zz_sql_runner_transaction WHERE name LIKE 'sqlRunnerTx%'", Long.class))
                .isZero();
    }

    @Configuration(proxyBeanMethods = false)
    @Import(SpringDbTestSupport.DatabaseConfig.class)
    static class Config {

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setConfiguration(new MybatisConfiguration());
            factory.setGlobalConfig(new GlobalConfig().setEnableSqlRunner(true));
            SqlSessionFactory sqlSessionFactory = factory.getObject();
            sqlSessionFactory.getConfiguration().addMapper(TransactionMapper.class);
            return sqlSessionFactory;
        }

        @Bean
        TransactionService transactionService() {
            return new TransactionService();
        }
    }

    interface TransactionMapper extends BaseMapper<TransactionRecord> {
    }

    @Data
    @TableName("zz_sql_runner_transaction")
    static class TransactionRecord {

        private Long id;
        private String name;
        private Integer age;
    }

    static class TransactionService {

        @Transactional(rollbackFor = RuntimeException.class)
        public void insertAndFail() {
            SqlRunner.db()
                    .insert("INSERT INTO zz_sql_runner_transaction (name, age) VALUES ({0}, {1})", "sqlRunnerTx1", 2);
            SqlRunner.db()
                    .insert("INSERT INTO zz_sql_runner_transaction (name, age) VALUES ({0}, {1})", "sqlRunnerTx2", 2);
            throw new MybatisPlusException("测试普通插入事务回滚");
        }
    }
}

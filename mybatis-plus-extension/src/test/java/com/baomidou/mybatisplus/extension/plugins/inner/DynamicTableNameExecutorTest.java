package com.baomidou.mybatisplus.extension.plugins.inner;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 动态表名在批量 / 复用执行器下的改写测试。
 * <p>
 * 见 issue #7371：{@link DynamicTableNameInnerInterceptor} 只在 {@code beforePrepare} 改写表名，
 * {@link org.apache.ibatis.executor.BatchExecutor} 与 {@link org.apache.ibatis.executor.ReuseExecutor} 在准备语句之前比较的是改写前的逻辑
 * SQL，于是第二条记录复用了第一条记录的语句。
 *
 * @since 3.5.20
 */
@Tag("unit")
class DynamicTableNameExecutorTest {

    private final AtomicReference<String> month = new AtomicReference<>("01");

    private DataSource dataSource;

    private SqlSessionFactory sqlSessionFactory;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new UnpooledDataSource("org.h2.Driver",
                "jdbc:h2:mem:dynamic_table_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1", "sa", "");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("create table t_cache_01 (id int primary key)");
            statement.execute("create table t_cache_02 (id int primary key)");
        }
        sqlSessionFactory = newSqlSessionFactory();
    }

    @Test
    void shouldWriteEachRecordIntoItsOwnTableWithSimpleExecutor() throws Exception {
        assertEachRecordLandsInItsMonthTable(ExecutorType.SIMPLE);
    }

    @Test
    void shouldWriteEachRecordIntoItsOwnTableWithBatchExecutor() throws Exception {
        assertEachRecordLandsInItsMonthTable(ExecutorType.BATCH);
    }

    @Test
    void shouldWriteEachRecordIntoItsOwnTableWithReuseExecutor() throws Exception {
        assertEachRecordLandsInItsMonthTable(ExecutorType.REUSE);
    }

    private void assertEachRecordLandsInItsMonthTable(ExecutorType executorType) throws Exception {
        try (SqlSession session = sqlSessionFactory.openSession(executorType)) {
            CacheMapper mapper = session.getMapper(CacheMapper.class);
            month.set("01");
            mapper.insert(1);
            month.set("02");
            mapper.insert(2);
            session.commit();
        }
        assertThat(idsOf("t_cache_01")).containsExactly(1);
        assertThat(idsOf("t_cache_02")).containsExactly(2);
    }

    private SqlSessionFactory newSqlSessionFactory() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        DynamicTableNameInnerInterceptor dynamicTableName = new DynamicTableNameInnerInterceptor(
                (sql, tableName) -> tableName + "_" + month.get());
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(dynamicTableName);
        configuration.addInterceptor(interceptor);
        configuration.addMapper(CacheMapper.class);
        return new MybatisSqlSessionFactoryBuilder().build(configuration);
    }

    private List<Integer> idsOf(String table) throws Exception {
        List<Integer> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery("select id from " + table + " order by id")) {
            while (resultSet.next()) {
                ids.add(resultSet.getInt(1));
            }
        }
        return ids;
    }

    public interface CacheMapper {

        @Insert("insert into t_cache values (#{id})")
        int insert(@Param("id") int id);
    }
}

package com.baomidou.mybatisplus.test.sqlrunner;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.toolkit.SqlRunner;
import com.baomidou.mybatisplus.test.DbTestSupport;
import com.baomidou.mybatisplus.test.h2.enums.AgeEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.transaction.TransactionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SqlRunner测试
 *
 * @author nieqiurong 2018/8/25 11:05.
 */
@Tag("integration")
class SqlRunnerTest extends DbTestSupport<SqlRunnerTest.RunnerMapper> {

    private final SqlRunner runner = SqlRunner.db(RunnerStudent.class);

    @Override
    protected GlobalConfig globalConfig() {
        return super.globalConfig().setEnableSqlRunner(true);
    }

    @Override
    protected List<InnerInterceptor> interceptors() {
        return List.of(new PaginationInnerInterceptor());
    }

    @Override
    protected TransactionFactory transactionFactory() {
        return new SpringManagedTransactionFactory();
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_sql_runner_student",
                "CREATE TABLE zz_sql_runner_student (id BIGINT PRIMARY KEY, name VARCHAR(100), age INTEGER)");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_sql_runner_student VALUES (1, 'Tom', 1), (2, 'Jerry', 1),"
                + "(12, 'student', 1), (13, 'test1', 1), (14, 'test2', 1), (15, 'test3', 1)";
    }

    interface RunnerMapper extends BaseMapper<RunnerStudent> {
    }

    @Data
    @TableName("zz_sql_runner_student")
    static class RunnerStudent {

        private Long id;
        private String name;
        private Integer age;
    }

    interface ManualCommitNoteMapper extends BaseMapper<ManualCommitNote> {
    }

    @Data
    @TableName("zz_sql_runner_manual_note")
    static class ManualCommitNote {

        private Long id;
    }

    @Test
    void keepsLiteralBracesInSqlWithoutArguments() {
        String json = "{\"state\":\"ready\"}";
        assertThat(runner.selectObj("select '{\"state\":\"ready\"}'")).isEqualTo(json);
        assertThat(runner.selectObj("select '{}'")).isEqualTo("{}");
        assertThat(runner.selectObj("select '\\{name}'")).isEqualTo("{name}");
        assertThat(runner.selectObj("select {0}", json)).isEqualTo(json);
    }

    @Test
    void selectsByScalarWithJdbcType() {
        assertThat(runner.selectList("select name from zz_sql_runner_student where name = {0,jdbcType=VARCHAR}", "Tom"))
                .containsExactly(Map.of("NAME", "Tom"));
    }

    @Test
    void insertsNullListElementWithJdbcType() {
        assertThat(
                runner.insert(
                        "insert into zz_sql_runner_student(id,name) values({0,jdbcType=BIGINT},{1,jdbcType=VARCHAR})",
                        Arrays.asList(102L, null)))
                .isTrue();
        assertThat(runner.selectCount("select count(*) from zz_sql_runner_student where id = 102 and name is null"))
                .isOne();
    }

    @Test
    void selectsByArrayIndexWithJdbcType() {
        assertThat(
                runner.selectList(
                        "select name from zz_sql_runner_student where id = {1,jdbcType=BIGINT}", new long[]{1L, 2L}))
                .containsExactly(Map.of("NAME", "Jerry"));
    }

    @Test
    void standaloneWritesCommitWithJdbcAutoCommitDisabled() throws SQLException {
        UnpooledDataSource ds = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:sqlrunner_manual_commit", "sa",
                "");
        ds.setAutoCommit(false);
        MybatisConfiguration config = new MybatisConfiguration(
                new Environment("test", new SpringManagedTransactionFactory(), ds));
        GlobalConfigUtils.getGlobalConfig(config).setEnableSqlRunner(true);
        config.addMapper(ManualCommitNoteMapper.class);
        new MybatisSqlSessionFactoryBuilder().build(config);
        SqlRunner manualRunner = SqlRunner.db(ManualCommitNote.class);
        try (Connection connection = ds.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE zz_sql_runner_manual_note (id INT PRIMARY KEY, note VARCHAR(20))");
            assertThat(manualRunner.insert("INSERT INTO zz_sql_runner_manual_note VALUES (1, {0})", "first")).isTrue();
            assertThat(
                    manualRunner
                            .selectCount("SELECT COUNT(*) FROM zz_sql_runner_manual_note WHERE note = {0}", "first"))
                    .isOne();
            assertThat(manualRunner.update("UPDATE zz_sql_runner_manual_note SET note = {0} WHERE id = 1", "second"))
                    .isTrue();
            assertThat(
                    manualRunner
                            .selectCount("SELECT COUNT(*) FROM zz_sql_runner_manual_note WHERE note = {0}", "second"))
                    .isOne();
            assertThat(manualRunner.delete("DELETE FROM zz_sql_runner_manual_note WHERE id = 1")).isTrue();
            assertThat(manualRunner.selectCount("SELECT COUNT(*) FROM zz_sql_runner_manual_note")).isZero();
        }
    }

    @Test
    void shouldSelectPageWithSqlRunner() {
        IPage<Map<String, Object>> page1 = runner.selectPage(new Page<>(1, 3), "select * from zz_sql_runner_student");
        assertThat(page1.getRecords()).hasSize(3);
        IPage<Map<String, Object>> page2 = runner
                .selectPage(new Page<>(1, 3), "select * from zz_sql_runner_student where id >= {0}", 0);
        assertThat(page2.getRecords()).hasSize(3);
        IPage<Map<String, Object>> page3 = runner
                .selectPage(new Page<>(1, 3), "select * from zz_sql_runner_student where id = {0}", 10086);
        assertThat(page3.getRecords()).isEmpty();
    }

    @Test
    void shouldInsertByDisorderParameter() {
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {3}, {2}, {1} )", "测试学生", 2,
                        "'六翻了'", 10000))
                .isTrue();
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student ( name, age, id ) VALUES ( {0}, {1}, {2} )", "测试学生2", 3,
                        10001))
                .isTrue();
        assertThat(runner.selectCount("select count(1) from zz_sql_runner_student where (id = 10000 or id = 10001)"))
                .isEqualTo(2);
    }

    @Test
    void shouldHandleSpecialParameters() {
        var name = "`测`的'的'\\//塞'2";
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {3}, {0}, {1} )", name, 2, "'六翻了'",
                        10004))
                .isTrue();
        assertThat(runner.selectObj("select id from zz_sql_runner_student where name = {0}", name)).isEqualTo(10004L);
        name = "`测`的'的'\\//塞'2" + "2";
        assertThat(runner.update("update zz_sql_runner_student set name = {0} where id = {1}", name, 10004L)).isTrue();
        assertThat(runner.selectObj("select id from zz_sql_runner_student where name = {0}", name)).isEqualTo(10004L);
    }

    @Test
    void shouldQueryByMap() {
        var map = Map.of("name", "test", "age", AgeEnum.TWO, "id", 11000L);
        assertThat(
                runner.insert("INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {id}, {name}, {age} )", map))
                .isTrue();
        Map<String, Object> resultMap = runner.selectOne("select * from zz_sql_runner_student where id = {id}", map);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(map.get("name"));
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.TWO.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(map.get("id"));
        map = new HashMap<>();
        map.put("name", "test");
        map.put("age", AgeEnum.TWO);
        map.put("id", 11100L);
        map.put("size", "测试size");
        assertThat(
                runner.insert("INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {id}, {size}, {age} )", map))
                .isTrue();
        resultMap = runner.selectOne("select * from zz_sql_runner_student where id = {id}", map);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(map.get("size"));
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.TWO.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(map.get("id"));
    }

    @Test
    void shouldQueryByEntity() {
        var entity = new RunnerStudent();
        entity.setId(11001L);
        entity.setName("test");
        entity.setAge(12);
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {id}, {name}, {age} )", entity))
                .isTrue();
    }

    @Data
    @AllArgsConstructor
    static class StudentDto {

        private Long id;

        private String name;

        private AgeEnum age;
    }

    @Test
    void shouldQueryByDto() {
        var studentDto = new StudentDto(11002L, "测试学生", AgeEnum.THREE);
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {id}, {name}, {age} )",
                        studentDto))
                .isTrue();
        Map<String, Object> resultMap = runner
                .selectOne("select * from zz_sql_runner_student where id = {id}", studentDto);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(studentDto.getName());
        assertThat(resultMap.get("AGE")).isEqualTo(studentDto.getAge().getValue());
        assertThat(resultMap.get("ID")).isEqualTo(studentDto.getId());
    }

    @Test
    void shouldQueryByArray() {
        var array = new Object[]{11003L, "测试学生", AgeEnum.THREE};
        assertThat(runner.insert("INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {0}, {1}, {2} )", array))
                .isTrue();
        Map<String, Object> resultMap = runner.selectOne("select * from zz_sql_runner_student where id = {0}", array);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo("测试学生");
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.THREE.getValue());
        resultMap = runner.selectOne("select * from zz_sql_runner_student where id = {0}", new long[]{11003L});
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo("测试学生");
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.THREE.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(11003L);
        assertThat(
                runner.selectOne(
                        "select * from zz_sql_runner_student where id = {0} and name= {1}",
                        (Object) new Object[]{11003L, "234"}))
                .isNull();
        assertThat(
                runner.selectOne(
                        "select * from zz_sql_runner_student where id = {0} and name= {1}",
                        new Object[]{11003L, "234"}))
                .isNull();
        assertThat(runner.selectOne("select * from zz_sql_runner_student where id = {0} and name= {1}", 11003L, "234"))
                .isNull();
    }

    @Test
    void shouldQueryByList() {
        var list = List.of(11004L, "测试学生", AgeEnum.THREE);
        assertThat(runner.insert("INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {0}, {1}, {2} )", list))
                .isTrue();
        Map<String, Object> resultMap = runner.selectOne("select * from zz_sql_runner_student where id = {0}", list);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo("测试学生");
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.THREE.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(11004L);
    }

    record StudentDtoRecord(Long id, String name, AgeEnum age) {

    }

    @Test
    void shouldQueryByRecord() {
        var studentDto = new StudentDtoRecord(11005L, "测试学生", AgeEnum.THREE);
        assertThat(
                runner.insert(
                        "INSERT INTO zz_sql_runner_student (id, name, age ) VALUES ( {id}, {name}, {age} )",
                        studentDto))
                .isTrue();
        Map<String, Object> resultMap = runner
                .selectOne("select * from zz_sql_runner_student where id = {id}", studentDto);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(studentDto.name);
        assertThat(resultMap.get("AGE")).isEqualTo(studentDto.age.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(studentDto.id);
    }

    @Test
    void shouldRunFullCrudWithSqlRunner() {
        assertThat(runner.insert("insert into zz_sql_runner_student(id,name,age) values({0},{1},{2})", 100, "100", 1))
                .isTrue();
        assertThat(runner.update("update zz_sql_runner_student set name = {0} where id = {1}", "老王", 100)).isTrue();
        assertThat(runner.selectObj("select name from zz_sql_runner_student where id = {0}", 100)).isEqualTo("老王");
        assertThat(runner.delete("delete from zz_sql_runner_student where id = {0}", 100)).isTrue();
        assertThat(runner.selectCount("select count(1) from zz_sql_runner_student where id = {0}", 100)).isZero();
    }

    @Test
    void shouldInsertWithSingleNullParameter() {
        assertThat(runner.insert("insert into zz_sql_runner_student(id,name) values(101,{0})", (Object) null)).isTrue();
        assertThat(runner.selectCount("select count(1) from zz_sql_runner_student where id = 101 and name is null"))
                .isEqualTo(1);
    }

    @Test
    void shouldUpdateWithSingleNullParameter() {
        assertThat(runner.update("update zz_sql_runner_student set name = {0} where id = 1", (Object) null)).isTrue();
        assertThat(runner.selectCount("select count(1) from zz_sql_runner_student where id = 1 and name is null"))
                .isEqualTo(1);
    }

    @Test
    void shouldSelectPageWithSingleNullParameter() {
        // {@code ? is null} 恒真，六行全部命中；分页窗口按 3 条切
        Page<Map<String, Object>> page = runner.selectPage(
                new Page<>(1, 3), "select * from zz_sql_runner_student where {0} is null order by id", (Object) null);
        assertThat(page.getTotal()).isEqualTo(6);
        assertThat(page.getRecords()).hasSize(3);
    }

    @Test
    void singleContainerParametersStillResolveNullElements() {
        assertThat(
                runner.insert(
                        "insert into zz_sql_runner_student(id,name) values({0},{1})", (Object) new Object[]{101, null}))
                .isTrue();
        assertThat(
                runner.insert("insert into zz_sql_runner_student(id,name) values({0},{1})", Arrays.asList(102, null)))
                .isTrue();
        Map<String, Object> values = new HashMap<>();
        values.put("id", 103);
        values.put("name", null);
        assertThat(runner.insert("insert into zz_sql_runner_student(id,name) values({id},{name})", values)).isTrue();
        assertThat(runner.selectCount("select count(1) from zz_sql_runner_student where name is null")).isEqualTo(3);
    }

}

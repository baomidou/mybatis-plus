package com.baomidou.mybatisplus.test.h2;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.toolkit.SqlRunner;
import com.baomidou.mybatisplus.test.h2.entity.H2Student;
import com.baomidou.mybatisplus.test.h2.enums.AgeEnum;
import com.baomidou.mybatisplus.test.h2.service.IH2StudentService;
import com.baomidou.mybatisplus.test.sqlrunner.Entity;
import com.baomidou.mybatisplus.test.sqlrunner.EntityMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SqlRunner测试
 *
 * @author nieqiurong 2018/8/25 11:05.
 */
@ExtendWith(SpringExtension.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@ContextConfiguration(locations = {"classpath:h2/spring-test-h2.xml"})
@Tag("integration")
class SqlRunnerTest {

    @Autowired
    private IH2StudentService studentService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void keepsLiteralBracesInSqlWithoutArguments() {
        var runner = SqlRunner.db();
        String json = "{\"state\":\"ready\"}";
        assertThat(runner.selectObj("select '{\"state\":\"ready\"}'")).isEqualTo(json);
        assertThat(runner.selectObj("select '{}'")).isEqualTo("{}");
        assertThat(runner.selectObj("select '\\{name}'")).isEqualTo("{name}");
        assertThat(runner.selectObj("select {0}", json)).isEqualTo(json);
    }

    @Test
    void selectsByScalarWithJdbcType() {
        assertThat(SqlRunner.db().selectList("select name from h2student where name = {0,jdbcType=VARCHAR}", "Tom"))
                .containsExactly(Map.of("NAME", "Tom"));
    }

    @Test
    void insertsNullListElementWithJdbcType() {
        assertThat(
                SqlRunner.db().insert(
                        "insert into h2student(id,name) values({0,jdbcType=BIGINT},{1,jdbcType=VARCHAR})",
                        Arrays.asList(102L, null)))
                .isTrue();
        assertThat(SqlRunner.db().selectCount("select count(*) from h2student where id = 102 and name is null"))
                .isOne();
    }

    @Test
    void selectsByArrayIndexWithJdbcType() {
        assertThat(
                SqlRunner.db()
                        .selectList("select name from h2student where id = {1,jdbcType=BIGINT}", new long[]{1L, 2L}))
                .containsExactly(Map.of("NAME", "Jerry"));
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM h2student");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (1, 'Tom', 1)");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (2, 'Jerry', 1)");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (12, '要开除的学生', 1)");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (13, 'test1', 1)");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (14, 'test2', 1)");
        jdbcTemplate.execute("insert into h2student (id, name, age) values (15, 'test3', 1)");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM h2student WHERE id > 15");
    }

    @Test
    void shouldSelectCountWithSqlRunner() {
        long count = SqlRunner.db().selectCount("select count(1) from h2student");
        assertThat(count > 0).isTrue();
        count = SqlRunner.db().selectCount("select count(1) from h2student where id > {0}", 0);
        assertThat(count > 0).isTrue();
        count = SqlRunner.db(H2Student.class).selectCount("select count(1) from h2student");
        assertThat(count > 0).isTrue();
        count = SqlRunner.db(H2Student.class).selectCount("select count(1) from h2student where id > {0}", 0);
        assertThat(count > 0).isTrue();
    }

    @Test
    @Transactional
    void shouldInsertWithSqlRunner() {
        assertThat(SqlRunner.db().insert("INSERT INTO h2student ( name, age ) VALUES ( {0}, {1} )", "测试学生", 2))
                .isTrue();
        assertThat(
                SqlRunner.db(H2Student.class)
                        .insert("INSERT INTO h2student ( name, age ) VALUES ( {0}, {1} )", "测试学生2", 3))
                .isTrue();
    }

    @Test
    void standaloneWritesCommitWithJdbcAutoCommitDisabled() throws SQLException {
        UnpooledDataSource ds = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:sqlrunner_manual_commit", "sa",
                "");
        ds.setAutoCommit(false);
        MybatisConfiguration config = new MybatisConfiguration(
                new Environment("test", new SpringManagedTransactionFactory(), ds));
        GlobalConfigUtils.getGlobalConfig(config).setEnableSqlRunner(true);
        config.addMapper(EntityMapper.class);
        new MybatisSqlSessionFactoryBuilder().build(config);
        SqlRunner runner = SqlRunner.db(Entity.class);
        try (Connection connection = ds.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE notes (id INT PRIMARY KEY, note VARCHAR(20))");
            assertThat(runner.insert("INSERT INTO notes VALUES (1, {0})", "first")).isTrue();
            assertThat(runner.selectCount("SELECT COUNT(*) FROM notes WHERE note = {0}", "first")).isOne();
            assertThat(runner.update("UPDATE notes SET note = {0} WHERE id = 1", "second")).isTrue();
            assertThat(runner.selectCount("SELECT COUNT(*) FROM notes WHERE note = {0}", "second")).isOne();
            assertThat(runner.delete("DELETE FROM notes WHERE id = 1")).isTrue();
            assertThat(runner.selectCount("SELECT COUNT(*) FROM notes")).isZero();
        }
    }

    @Test
    void shouldRollbackWithSqlRunnerTransactional() {
        // SqlRunner 的插入也要挂在服务方法的事务上：异常抛出后两行 sqlRunnerTx 必须一起回滚
        assertThatThrownBy(() -> studentService.shouldRunSqlRunnerTransactional())
                .isInstanceOf(MybatisPlusException.class);
        assertThat(studentService.list(new QueryWrapper<H2Student>().like("name", "sqlRunnerTx")))
                .as("回滚后不该留下 name 含 sqlRunnerTx 的行").isEmpty();
    }

    @Test
    void shouldSelectPageWithSqlRunner() {
        IPage<Map<String, Object>> page1 = SqlRunner.db().selectPage(new Page<>(1, 3), "select * from h2student");
        assertThat(page1.getRecords().size()).isEqualTo(3);
        IPage<Map<String, Object>> page2 = SqlRunner.db()
                .selectPage(new Page<>(1, 3), "select * from h2student where id >= {0}", 0);
        assertThat(page2.getRecords().size()).isEqualTo(3);
        IPage<Map<String, Object>> page3 = SqlRunner.db()
                .selectPage(new Page<>(1, 3), "select * from h2student where id = {0}", 10086);
        assertThat(page3.getRecords().size()).isEqualTo(0);
    }

    @Test
    void shouldInsertByDisorderParameter() {
        assertThat(
                SqlRunner.db().insert(
                        "INSERT INTO h2student (id, name, age ) VALUES ( {3}, {2}, {1} )", "测试学生", 2, "'六翻了'", 10000))
                .isTrue();
        assertThat(
                SqlRunner.db(H2Student.class)
                        .insert("INSERT INTO h2student ( name, age, id ) VALUES ( {0}, {1}, {2} )", "测试学生2", 3, 10001))
                .isTrue();
        assertThat(SqlRunner.db().selectCount("select count(1) from h2student where (id = 10000 or id = 10001)"))
                .isEqualTo(2);
    }

    @Test
    void shouldHandleSpecialParameters() {
        var name = "`测`的'的'\\//塞'2";
        assertThat(
                SqlRunner.db().insert(
                        "INSERT INTO h2student (id, name, age ) VALUES ( {3}, {0}, {1} )", name, 2, "'六翻了'", 10004))
                .isTrue();
        assertThat(SqlRunner.db().selectObj("select id from h2student where name = {0}", name)).isEqualTo(10004L);
        name = "`测`的'的'\\//塞'2" + "2";
        assertThat(SqlRunner.db().update("update h2student set name = {0} where id = {1}", name, 10004L)).isTrue();
        assertThat(SqlRunner.db().selectObj("select id from h2student where name = {0}", name)).isEqualTo(10004L);
    }

    @Test
    void shouldQueryByMap() {
        var map = Map.of("name", "test", "age", AgeEnum.TWO, "id", 11000L);
        assertThat(SqlRunner.db().insert("INSERT INTO h2student (id, name, age ) VALUES ( {id}, {name}, {age} )", map))
                .isTrue();
        Map<String, Object> resultMap = SqlRunner.db().selectOne("select * from h2student where id = {id}", map);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(map.get("name"));
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.TWO.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(map.get("id"));
        map = new HashMap<>();
        map.put("name", "test");
        map.put("age", AgeEnum.TWO);
        map.put("id", 11100L);
        map.put("size", "测试size");
        assertThat(SqlRunner.db().insert("INSERT INTO h2student (id, name, age ) VALUES ( {id}, {size}, {age} )", map))
                .isTrue();
        resultMap = SqlRunner.db().selectOne("select * from h2student where id = {id}", map);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(map.get("size"));
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.TWO.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(map.get("id"));
    }

    @Test
    void shouldQueryByEntity() {
        var entity = new H2Student();
        entity.setId(11001L);
        entity.setName("test");
        entity.setAge(12);
        assertThat(
                SqlRunner.db().insert("INSERT INTO h2student (id, name, age ) VALUES ( {id}, {name}, {age} )", entity))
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
                SqlRunner.db()
                        .insert("INSERT INTO h2student (id, name, age ) VALUES ( {id}, {name}, {age} )", studentDto))
                .isTrue();
        Map<String, Object> resultMap = SqlRunner.db().selectOne("select * from h2student where id = {id}", studentDto);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(studentDto.getName());
        assertThat(resultMap.get("AGE")).isEqualTo(studentDto.getAge().getValue());
        assertThat(resultMap.get("ID")).isEqualTo(studentDto.getId());
    }

    @Test
    void shouldQueryByArray() {
        var array = new Object[]{11003L, "测试学生", AgeEnum.THREE};
        assertThat(SqlRunner.db().insert("INSERT INTO h2student (id, name, age ) VALUES ( {0}, {1}, {2} )", array))
                .isTrue();
        Map<String, Object> resultMap = SqlRunner.db().selectOne("select * from h2student where id = {0}", array);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo("测试学生");
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.THREE.getValue());
        resultMap = SqlRunner.db().selectOne("select * from h2student where id = {0}", new long[]{11003L});
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo("测试学生");
        assertThat(resultMap.get("AGE")).isEqualTo(AgeEnum.THREE.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(11003L);
        assertThat(
                SqlRunner.db().selectOne(
                        "select * from h2student where id = {0} and name= {1}", (Object) new Object[]{11003L, "234"}))
                .isNull();
        assertThat(
                SqlRunner.db()
                        .selectOne("select * from h2student where id = {0} and name= {1}", new Object[]{11003L, "234"}))
                .isNull();
        assertThat(SqlRunner.db().selectOne("select * from h2student where id = {0} and name= {1}", 11003L, "234"))
                .isNull();
    }

    @Test
    void shouldQueryByList() {
        var list = List.of(11004L, "测试学生", AgeEnum.THREE);
        assertThat(SqlRunner.db().insert("INSERT INTO h2student (id, name, age ) VALUES ( {0}, {1}, {2} )", list))
                .isTrue();
        Map<String, Object> resultMap = SqlRunner.db().selectOne("select * from h2student where id = {0}", list);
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
                SqlRunner.db()
                        .insert("INSERT INTO h2student (id, name, age ) VALUES ( {id}, {name}, {age} )", studentDto))
                .isTrue();
        Map<String, Object> resultMap = SqlRunner.db().selectOne("select * from h2student where id = {id}", studentDto);
        assertThat(resultMap).isNotNull();
        assertThat(resultMap.get("NAME")).isEqualTo(studentDto.name);
        assertThat(resultMap.get("AGE")).isEqualTo(studentDto.age.getValue());
        assertThat(resultMap.get("ID")).isEqualTo(studentDto.id);
    }

    @Test
    void shouldRunFullCrudWithSqlRunner() {
        assertThat(SqlRunner.db().insert("insert into h2student(id,name,age) values({0},{1},{2})", 100, "100", 1))
                .isTrue();
        assertThat(SqlRunner.db().update("update h2student set name = {0} where id = {1}", "老王", 100)).isTrue();
        assertThat(SqlRunner.db().selectObj("select name from h2student where id = {0}", 100)).isEqualTo("老王");
        assertThat(SqlRunner.db().delete("delete from h2student where id = {0}", 100)).isTrue();
        assertThat(SqlRunner.db().selectCount("select count(1) from h2student where id = {0}", 100)).isZero();
    }

    /**
     * 以下四例自 {@code test.sqlrunner.SqlRunnerTest} 并入：同一个 SqlRunner 不该有两处测试， 它测的是单个 null 实参的绑定，与用哪套夹具无关。
     */
    @Test
    void shouldInsertWithSingleNullParameter() {
        assertThat(SqlRunner.db().insert("insert into h2student(id,name) values(101,{0})", (Object) null)).isTrue();
        assertThat(SqlRunner.db().selectCount("select count(1) from h2student where id = 101 and name is null"))
                .isEqualTo(1);
    }

    @Test
    void shouldUpdateWithSingleNullParameter() {
        assertThat(SqlRunner.db().update("update h2student set name = {0} where id = 1", (Object) null)).isTrue();
        assertThat(SqlRunner.db().selectCount("select count(1) from h2student where id = 1 and name is null"))
                .isEqualTo(1);
    }

    @Test
    void shouldSelectPageWithSingleNullParameter() {
        // {@code ? is null} 恒真，六行全部命中；分页窗口按 3 条切
        Page<Map<String, Object>> page = SqlRunner.db()
                .selectPage(new Page<>(1, 3), "select * from h2student where {0} is null order by id", (Object) null);
        assertThat(page.getTotal()).isEqualTo(6);
        assertThat(page.getRecords()).hasSize(3);
    }

    @Test
    void singleContainerParametersStillResolveNullElements() {
        assertThat(
                SqlRunner.db()
                        .insert("insert into h2student(id,name) values({0},{1})", (Object) new Object[]{101, null}))
                .isTrue();
        assertThat(SqlRunner.db().insert("insert into h2student(id,name) values({0},{1})", Arrays.asList(102, null)))
                .isTrue();
        Map<String, Object> values = new HashMap<>();
        values.put("id", 103);
        values.put("name", null);
        assertThat(SqlRunner.db().insert("insert into h2student(id,name) values({id},{name})", values)).isTrue();
        assertThat(SqlRunner.db().selectCount("select count(1) from h2student where name is null")).isEqualTo(3);
    }

}

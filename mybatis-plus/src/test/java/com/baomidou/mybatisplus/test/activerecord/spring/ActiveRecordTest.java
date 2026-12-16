package com.baomidou.mybatisplus.test.activerecord.spring;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.cache.decorators.SerializedCache;
import org.apache.ibatis.cache.impl.PerpetualCache;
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

/**
 * ActiveRecord 测试
 *
 * @author nieqiurong 2018/7/27.
 */
@SpringJUnitConfig(ActiveRecordTest.Config.class)
@Tag("integration")
@Slf4j
class ActiveRecordTest extends SpringDbTestSupport {

    @Autowired
    private TransactionService transactionService;

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_active_record_student",
                "CREATE TABLE zz_active_record_student (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(30), age INT)");
    }

    @Override
    protected String tableDataSql() {
        return "INSERT INTO zz_active_record_student (id,name,age) VALUES (1,'Tom',1),(2,'Jerry',1),(12,'student',1),(13,'test1',1),(14,'test2',1),(15,'test3',1)";
    }

    @Test
    @Transactional
    void shouldInsertWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent(3L, "测试学生", 2);
        assertThat(student.insert()).isTrue();
        assertThat(student.getId()).isEqualTo(3);
        student.setId(null);
        assertThat(student.insert()).isTrue();
    }

    @Test
    void shouldUpdateWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent(1L, "Tom长大了", 2);
        assertThat(student.updateById()).isTrue();
        student.setName("不听话的学生");
        assertThat(student.update(new QueryWrapper<ActiveRecordStudent>().gt("id", 10))).isTrue();
    }

    @Test
    void shouldSelectByIdWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        student.setId(1L);
        assertThat(student.selectById()).isNotNull();
        assertThat(student.selectById(1L)).isNotNull();
    }

    @Test
    void shouldSelectByIdAfterCacheRoundTrip() {
        SerializedCache cache = new SerializedCache(new PerpetualCache("student"));
        cache.putObject(1L, new ActiveRecordStudent().selectById(1L));

        ActiveRecordStudent cached = (ActiveRecordStudent) cache.getObject(1L);
        assertThat(cached.pkVal()).isEqualTo(1L);
        assertThat(cached.selectById().getName()).isEqualTo("Tom");
    }

    @Test
    void shouldSelectListWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        List<ActiveRecordStudent> students = student.selectList(new QueryWrapper<>(student));
        students.forEach($this -> log.info("用户信息:{}", $this));
        assertThat(students.size() > 1).isTrue();
    }

    @Test
    void shouldSelectPageWithActiveRecord() {
        IPage<ActiveRecordStudent> page = new Page<>(1, 10);
        ActiveRecordStudent student = new ActiveRecordStudent();
        page = student.selectPage(page, new QueryWrapper<>(student));
        List<ActiveRecordStudent> records = page.getRecords();
        log.info("总数:{}", page.getTotal());
        records.forEach($this -> log.info("用户信息:{}", $this));
        assertThat(page.getTotal() > 1).isTrue();
    }

    @Test
    void shouldSelectCountWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        long count = new ActiveRecordStudent().selectCount(new QueryWrapper<>(student));
        log.info("count:{}", count);
        assertThat(count > 1).isTrue();
    }

    @Test
    void shouldInsertOrUpdateWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent(2L, "Jerry也长大了", 2);
        assertThat(student.insertOrUpdate()).isTrue();
        student.setId(null);
        assertThat(student.insertOrUpdate()).isTrue();
    }

    @Test
    void shouldSelectAllWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        List<ActiveRecordStudent> students = student.selectAll();
        assertThat(students).isNotNull();
        students.forEach($this -> log.info("用户信息:{}", $this));
    }

    @Test
    void shouldSelectOneWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        assertThat(student.selectOne(new QueryWrapper<>())).isNotNull();
    }

    @Test
    void shouldRollbackTransactionWithActiveRecord() {
        // 服务方法插三条 ActiveRecord 记录后抛异常，@Transactional 的回滚必须把三行一起带走；
        // 用 assertThatThrownBy 代替 try/catch，避免"根本没抛异常"时静默通过。
        assertThatThrownBy(() -> transactionService.shouldRunTransactional()).isInstanceOf(MybatisPlusException.class)
                .hasMessage("测试AR事务回滚");
        List<ActiveRecordStudent> students = new ActiveRecordStudent()
                .selectList(new QueryWrapper<ActiveRecordStudent>().lambda().like(ActiveRecordStudent::getName, "tx"));
        assertThat(students).as("回滚后不该留下 name 含 tx 的行").isEmpty();
    }

    @Test
    void shouldDeleteWithActiveRecord() {
        ActiveRecordStudent student = new ActiveRecordStudent();
        student.setId(2L);
        assertThat(student.deleteById()).isTrue();
        assertThat(student.deleteById(12L)).isTrue();
        assertThat(student.delete(new QueryWrapper<ActiveRecordStudent>().gt("id", 10))).isTrue();
    }

    @Test
    void sqlCommentTest() {
        String name = "name1", nameNew = "name1New";
        ActiveRecordStudent student = new ActiveRecordStudent().setName(name).setAge(2);
        student.delete(new QueryWrapper<ActiveRecordStudent>().comment("deleteAllStu"));
        assertThat(student.insert()).isTrue();
        boolean updated = new ActiveRecordStudent().setName(nameNew).update(
                new QueryWrapper<ActiveRecordStudent>().comment("updateStuName1").lambda()
                        .eq(ActiveRecordStudent::getName, name));
        assertThat(updated).isTrue();
        ActiveRecordStudent h2Student = student.selectOne(
                new QueryWrapper<ActiveRecordStudent>().lambda().comment("getStuByUniqueName")
                        .eq(ActiveRecordStudent::getName, nameNew));
        assertThat(h2Student).isNotNull();
        LambdaQueryWrapper<ActiveRecordStudent> queryWrapper = new QueryWrapper<ActiveRecordStudent>().lambda()
                .ge(ActiveRecordStudent::getAge, 1);
        long userCount = student.selectCount(queryWrapper.comment("getStuCount"));
        assertThat(userCount).isEqualTo(1);
        List<ActiveRecordStudent> h2StudentList = student.selectList(queryWrapper.comment("getStuList"));
        assertThat(h2StudentList.size()).isEqualTo(1);
        IPage<ActiveRecordStudent> h2StudentIPage = student
                .selectPage(new Page<>(1, 10), queryWrapper.comment("getStuPage"));
        assertThat(h2StudentIPage.getRecords().size()).isEqualTo(1);
    }
    @Configuration(proxyBeanMethods = false)
    @Import(SpringDbTestSupport.DatabaseConfig.class)
    static class Config {

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisSqlSessionFactoryBean bean = new MybatisSqlSessionFactoryBean();
            bean.setDataSource(dataSource);
            var interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
            bean.setPlugins(interceptor);
            SqlSessionFactory sqlSessionFactory = bean.getObject();
            sqlSessionFactory.getConfiguration().addMapper(ActiveRecordMapper.class);
            return sqlSessionFactory;
        }

        @Bean
        TransactionService transactionService() {
            return new TransactionService();
        }
    }

    interface ActiveRecordMapper extends BaseMapper<ActiveRecordStudent> {
    }

    static class TransactionService {

        @Transactional(rollbackFor = RuntimeException.class)
        public void shouldRunTransactional() {
            new ActiveRecordStudent(null, "tx1", 2).insert();
            new ActiveRecordStudent(null, "tx2", 2).insert();
            new ActiveRecordStudent(null, "tx3", 2).insert();
            throw new MybatisPlusException("测试AR事务回滚");
        }
    }

    @Data
    @NoArgsConstructor
    @Accessors(chain = true)
    @TableName("zz_active_record_student")
    static class ActiveRecordStudent extends Model<ActiveRecordStudent> {

        @TableId(type = IdType.AUTO)
        private Long id;
        private String name;
        private Integer age;

        ActiveRecordStudent(Long id, String name, Integer age) {
            this.id = id;
            this.name = name;
            this.age = age;
        }
    }

}

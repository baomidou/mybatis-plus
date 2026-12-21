package com.baomidou.mybatisplus.test.batch.spring;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.exceptions.MybatisPlusException;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserServiceBatchTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserServiceBatchTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_batch_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldBatchTransactional() {
        assertThatThrownBy(() -> userService.batchTransactional()).isInstanceOf(MybatisPlusException.class);
        assertThat(userService.list(new QueryWrapper<H2User>().like("name", "batch")))
                .as("batchTransactional 回滚后不该留下 name 含 batch 的行").isEmpty();
    }

    @Test
    void shouldSimpleTransactional() {
        assertThatThrownBy(() -> userService.simpleTransactional()).isInstanceOf(MybatisPlusException.class);
        assertThat(userService.list(new QueryWrapper<H2User>().like("name", "simple")))
                .as("simpleTransactional 回滚后不该留下 name 含 simple 的行").isEmpty();
    }

    @Test
    void shouldSaveOrUpdateBatchTransactional() {
        assertThatThrownBy(() -> userService.saveOrUpdateBatchTransactional()).isInstanceOf(MybatisPlusException.class);
        assertThat(userService.list(new QueryWrapper<H2User>().like("name", "savOrUpdate")))
                .as("saveOrUpdateBatchTransactional 回滚后不该留下 name 含 savOrUpdate 的行").isEmpty();
    }

    @Test
    void shouldSaveBatch() {
        assertThat(userService.saveBatch(List.of(new H2User("saveBatch0")), IRepository.DEFAULT_BATCH_SIZE)).isTrue();
        assertThat(
                userService.saveBatch(
                        List.of(
                                new H2User("saveBatch1"), new H2User("saveBatch2"), new H2User("saveBatch3"),
                                new H2User("saveBatch4")),
                        IRepository.DEFAULT_BATCH_SIZE))
                .isTrue();
        assertThat(userService.count(new QueryWrapper<H2User>().like("name", "saveBatch"))).isEqualTo(5);
        assertThat(
                userService.saveBatch(
                        List.of(
                                new H2User("saveBatch5"), new H2User("saveBatch6"), new H2User("saveBatch7"),
                                new H2User("saveBatch8")),
                        2))
                .isTrue();
        assertThat(userService.count(new QueryWrapper<H2User>().like("name", "saveBatch"))).isEqualTo(9);
    }

    @Test
    void shouldUpdateBatch() {
        assertThat(
                userService.updateBatchById(
                        Arrays.asList(
                                new H2User(1010L, "batch1010"), new H2User(1011L, "batch1011"),
                                new H2User(1010L, "batch1010"), new H2User(1012L, "batch1012")),
                        IRepository.DEFAULT_BATCH_SIZE))
                .isTrue();
        assertThat(userService.getById(1010L).getName()).isEqualTo("batch1010");
        assertThat(userService.getById(1011L).getName()).isEqualTo("batch1011");
        assertThat(userService.getById(1012L).getName()).isEqualTo("batch1012");
        assertThat(
                userService.updateBatchById(
                        Arrays.asList(
                                new H2User(1010L, "batch1010A"), new H2User(1011L, "batch1011A"),
                                new H2User(1010L, "batch1010"), new H2User(1012L, "batch1012")),
                        1))
                .isTrue();
        assertThat(userService.getById(1010L).getName()).isEqualTo("batch1010");
        assertThat(userService.getById(1011L).getName()).isEqualTo("batch1011A");
        assertThat(userService.getById(1012L).getName()).isEqualTo("batch1012");
    }

    @Test
    void shouldSaveOrUpdateBatch() {
        assertThat(
                userService
                        .saveOrUpdateBatch(
                                Arrays.asList(
                                        new H2User(1010L, "batch1010"), new H2User("batch1011"),
                                        new H2User(1010L, "batch1010"), new H2User("batch1015")),
                                IRepository.DEFAULT_BATCH_SIZE))
                .isTrue();
        assertThat(userService.getById(1010L).getName()).isEqualTo("batch1010");
        assertThat(userService.count(new QueryWrapper<H2User>().eq("name", "batch1011"))).isEqualTo(1);
        assertThat(userService.count(new QueryWrapper<H2User>().eq("name", "batch1015"))).isEqualTo(1);
        assertThat(
                userService.saveOrUpdateBatch(
                        Arrays.asList(
                                new H2User(1010L, "batch1010A"), new H2User("batch1011AB"),
                                new H2User(1010L, "batch1010"), new H2User("batch1016")),
                        1))
                .isTrue();
        assertThat(userService.getById(1010L).getName()).isEqualTo("batch1010");
        assertThat(userService.count(new QueryWrapper<H2User>().eq("name", "batch1011AB"))).isEqualTo(1);
        assertThat(userService.count(new QueryWrapper<H2User>().eq("name", "batch1016"))).isEqualTo(1);
    }

    @Test
    void shouldMixSimpleAndBatchOps() {
        assertThat(userService.save(new H2User("testSimpleAndBatch1", 0))).isTrue();
        assertThat(userService.count(new QueryWrapper<H2User>().eq("name", "testSimpleAndBatch1"))).isEqualTo(1);
        assertThat(
                userService.saveOrUpdateBatch(
                        Arrays.asList(
                                new H2User("testSimpleAndBatch2"), new H2User("testSimpleAndBatch3"),
                                new H2User("testSimpleAndBatch4")),
                        1))
                .isTrue();
        assertThat(userService.count(new QueryWrapper<H2User>().like("name", "testSimpleAndBatch"))).isEqualTo(4);
    }

    @Test
    void shouldMixSimpleAndBatchTransactional() {
        assertThatThrownBy(() -> userService.simpleAndBatchTransactional()).isInstanceOf(MybatisPlusException.class);
        assertThat(userService.list(new QueryWrapper<H2User>().like("name", "simpleAndBatchTx")))
                .as("simpleAndBatchTransactional 回滚后不该留下 name 含 simpleAndBatchTx 的行").isEmpty();
    }

    @Test
    void shouldThrowOnSaveBatchException() {
        // 同一批次里两条记录主键撞了，MyBatis 会把 SQL 异常翻译成 Spring 的 DataAccessException 抛出来
        assertThatThrownBy(
                () -> userService.saveBatch(
                        Arrays.asList(new H2User(1L, "tom"), new H2User(1L, "andy")), IRepository.DEFAULT_BATCH_SIZE))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void shouldClearSqlSessionCache() {
        H2User h2User;
        h2User = userService.getById(996102919L);
        assertThat(h2User).isNull();
        userService.saveBatch(Collections.singletonList(new H2User(996102919L, "靓仔")), IRepository.DEFAULT_BATCH_SIZE);
        h2User = userService.getById(996102919L);
        assertThat(h2User).isNotNull();
    }

    @Test
    void shouldSaveBatchWithoutTransactional1() {
        userService.saveBatchNoTransactional1();
        assertThat(userService.count(new QueryWrapper<H2User>().like("name", "saveBatchNoTransactional1")))
                .isEqualTo(3);
    }

    @Test
    void shouldSaveBatchWithoutTransactional2() {
        // 方法上没有事务，异常前已经 flush 的三行会留在库里，不会跟着后面的语句一起回滚
        assertThatThrownBy(() -> userService.saveBatchNoTransactional2()).isInstanceOf(RuntimeException.class);
        assertThat(userService.count(new QueryWrapper<H2User>().like("name", "saveBatchNoTransactional2")))
                .as("无事务时异常前写入的三行应当留下").isEqualTo(3);
    }

    /**
     * CTO 说批量插入性能不行，让我们来分析一下问题在哪里
     */
    @Test
    void shouldSaveBatchInBatches() {
        long before = userService.count();
        List<H2User> users = mockUser(10_000, 99989);
        assertThat(userService.saveBatch(users, IRepository.DEFAULT_BATCH_SIZE)).isTrue();
        // 卧槽，速度挺快的，而且一万条真的落库了
        assertThat(userService.count()).isEqualTo(before + 10_000L);
    }

    @Test
    void shouldSaveOrUpdateTransactional1() {
        var id = IdWorker.getId();
        var userList = List
                .of(new H2User(id, "test-1"), new H2User(IdWorker.getId(), "test-2"), new H2User(id, "test-3"));
        assertThatThrownBy(() -> userService.saveOrUpdateTransactional1(userList))
                .isExactlyInstanceOf(PersistenceException.class);
    }

    @Test
    void shouldSaveOrUpdateTransactional2() {
        var id = IdWorker.getId();
        var userList = List
                .of(new H2User(id, "test-1"), new H2User(IdWorker.getId(), "test-2"), new H2User(id, "test-3"));
        userService.saveOrUpdateTransactional2(userList);
        assertThat(userService.getById(id).getName()).isEqualTo("test-3");
    }
}

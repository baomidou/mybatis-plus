package com.baomidou.mybatisplus.test.batch.spring;

import com.baomidou.mybatisplus.core.batch.MybatisBatch;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.MybatisBatchUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.toolkit.SqlHelper;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.H2UserMapper;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.executor.BatchResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserMapperBatchTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserMapperBatchTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_mbatch_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void shouldSaveBatchViaMapper() {
        var list = List.of(new H2User("秋秋1"), new H2User("秋秋2"));
        List<BatchResult> batchResults = h2UserMapper.insert(list);
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.get(0).getUpdateCounts().length).isEqualTo(2);
    }

    @Test
    void shouldUpdateBatchViaMapper() {
        var list = List.of(new H2User("秋秋1"), new H2User("秋秋2"));
        h2UserMapper.insert(list);
        for (H2User h2User : list) {
            h2User.setName("test" + 1);
        }
        List<BatchResult> batchResults = h2UserMapper.updateById(list);
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.get(0).getUpdateCounts().length).isEqualTo(2);
    }

    @Test
    void shouldRollbackBatchTransaction() {
        List<H2User> h2UserList = Arrays.asList(new H2User(1000036L, "测试12323232"), new H2User(10000367L, "测试3323232"));
        try {
            transactionTemplate.execute((TransactionCallback<List<BatchResult>>) status -> {
                MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
                // 执行批量插入
                MybatisBatchUtils.execute(sqlSessionFactory, h2UserList, mapperMethod.insert());
                throw new RuntimeException("出错了");
            });
        } catch (Exception exception) {
            for (H2User h2User : h2UserList) {
                assertThat(h2UserMapper.selectById(h2User.getTestId())).isNull();
            }
        }
        transactionTemplate.execute(status -> {
            MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
            // 执行批量插入
            return MybatisBatchUtils.execute(sqlSessionFactory, h2UserList, mapperMethod.insert());
        });
        for (H2User h2User : h2UserList) {
            assertThat(h2UserMapper.selectById(h2User.getTestId())).isNotNull();
        }
    }

    @Test
    void shouldInsertBatch() {
        int batchSize = 1000;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User("test" + i));
        }
        MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
        // 执行批量插入
        List<BatchResult> batchResults = MybatisBatchUtils
                .execute(sqlSessionFactory, h2UserList, mapperMethod.insert());
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        int[] updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
        List<Long> ids = Arrays.asList(120000L, 120001L);
        MybatisBatch.Method<H2User> method = new MybatisBatch.Method<>(H2UserMapper.class);
        assertThat(SqlHelper.retBool(MybatisBatchUtils.execute(sqlSessionFactory, ids, method.insert(H2User::ofId))))
                .isTrue();
    }

    @Test
    void shouldInsertBatchByCustomMethod() {
        int batchSize = 1000;
        List<BatchResult> batchResults;
        int[] updateCounts;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User("myInsertWithoutParam" + i));
        }
        MybatisBatch.Method<H2User> method = new MybatisBatch.Method<>(H2UserMapper.class);
        // 执行批量插入
        batchResults = MybatisBatchUtils.execute(sqlSessionFactory, h2UserList, method.get("myInsertWithoutParam"));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
        h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User("myInsertWithParam" + i));
        }
        // 执行批量插入
        batchResults = MybatisBatchUtils.execute(
                sqlSessionFactory, h2UserList,
                method.get("myInsertWithParam", parameter -> Map.of("user1", parameter)));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
        h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User("myInsertWithParam" + i));
        }
        batchResults = MybatisBatchUtils.execute(
                sqlSessionFactory, h2UserList,
                method.get("myInsertWithParam", parameter -> Map.of("user1", parameter)));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
    }

    @Test
    void shouldDeleteByIds() {
        List<BatchResult> batchResults;
        int batchSize = 1000;
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            ids.add((long) 7120000 + i);
        }
        List<H2User> userList = new ArrayList<>();
        MybatisBatch.Method<H2User> method = new MybatisBatch.Method<>(H2UserMapper.class);
        // 转换成实体进行逻辑删除
        batchResults = MybatisBatchUtils.execute(sqlSessionFactory, ids, method.deleteById(id -> {
            H2User h2User = H2User.ofId(id);
            userList.add(h2User);
            return h2User;
        }));
        assertThat(SqlHelper.retBool(batchResults)).isFalse();
        int[] updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
        for (H2User h2User : userList) {
            assertThat(h2User.getLastUpdatedDt()).isNotNull();
        }
        // 不能走填充
        batchResults = MybatisBatchUtils.execute(sqlSessionFactory, ids, method.deleteById());
        assertThat(SqlHelper.retBool(batchResults)).isFalse();
        updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
    }

    @Test
    void shouldUpdateBatch() {
        int batchSize = 1000;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User(Long.valueOf(30000 + i), "test" + i));
        }
        MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
        // 执行批量更新
        List<BatchResult> batchResults = MybatisBatchUtils
                .execute(sqlSessionFactory, h2UserList, mapperMethod.updateById());
        assertThat(SqlHelper.retBool(batchResults)).isFalse();
        int[] updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);

        List<Long> ids = Arrays.asList(120000L, 120001L);
        MybatisBatch.Method<H2User> method = new MybatisBatch.Method<>(H2UserMapper.class);

        assertThat(
                SqlHelper.retBool(
                        MybatisBatchUtils.execute(
                                sqlSessionFactory, ids,
                                method.update(
                                        id -> Wrappers.<H2User>lambdaUpdate().set(H2User::getName, "updateTest")
                                                .eq(H2User::getTestId, id)))))
                .isFalse();
        assertThat(
                SqlHelper.retBool(
                        MybatisBatchUtils.execute(
                                sqlSessionFactory, ids,
                                method.update(
                                        id -> new H2User().setName("updateTest2"),
                                        id -> Wrappers.<H2User>lambdaUpdate().eq(H2User::getTestId, id)))))
                .isFalse();

        assertThat(
                SqlHelper.retBool(
                        MybatisBatchUtils.execute(
                                sqlSessionFactory, h2UserList,
                                method.update(
                                        user -> Wrappers.<H2User>update().set("name", "updateTest3")
                                                .eq("test_id", user.getTestId())))))
                .isFalse();
        assertThat(
                SqlHelper.retBool(
                        MybatisBatchUtils.execute(
                                sqlSessionFactory, h2UserList,
                                method.update(
                                        user -> new H2User("updateTests4"),
                                        p -> Wrappers.<H2User>update().eq("test_id", p.getTestId())))))
                .isFalse();
    }

    @Test
    void shouldSaveOrUpdateBatchWithoutSharedSession() {
        int batchSize = 10;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User(Long.valueOf(40000 + i), "test" + i));
        }
        MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
        List<BatchResult> batchResults = MybatisBatchUtils.saveOrUpdate(
                sqlSessionFactory, h2UserList, mapperMethod.insert(),
                ((sqlSession, h2User) -> h2UserMapper.selectById(h2User.getTestId()) == null),
                mapperMethod.updateById());
        // 没有使用共享的sqlSession,由于都是新增返回还是一个批次
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        int[] updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
    }

    @Test
    void shouldSaveOrUpdateBatchViaMapperWithSharedSession() {
        int batchSize = 10;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User(Long.valueOf(140000 + i), "test" + i));
        }
        List<BatchResult> batchResults = h2UserMapper.insertOrUpdate(h2UserList);
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.size()).isEqualTo(batchSize);
        // 使用共享的sqlSession,等于每次都是刷新了,批次总结果集就等于数据大小了
        for (BatchResult batchResult : batchResults) {
            assertThat(batchResult.getUpdateCounts().length).isEqualTo(1);
            assertThat(batchResult.getUpdateCounts()[0]).isEqualTo(1);
        }
    }

    @Test
    void shouldSaveOrUpdateBatchViaMapperWithExistChecker() {
        int batchSize = 10;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User(Long.valueOf(40000 + i), "test" + i));
        }
        List<BatchResult> batchResults = h2UserMapper.insertOrUpdate(
                h2UserList, ((sqlSession, h2User) -> h2UserMapper.selectById(h2User.getTestId()) == null));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        // 没有使用共享的sqlSession,由于都是新增返回还是一个批次
        int[] updateCounts = batchResults.get(0).getUpdateCounts();
        assertThat(updateCounts.length).isEqualTo(batchSize);
    }

    @Test
    void shouldThrowOnDuplicateKeyWithUnsharedSession() {
        var id = IdWorker.getId();
        var h2UserList = List
                .of(new H2User(id, "testSaveOrUpdateBatchMapper3"), new H2User(id, "testSaveOrUpdateBatchMapper3-1"));
        // 由于没有共享一个sqlSession,第二条记录selectById的时候第一个sqlSession的数据还没提交,会执行插入导致主键冲突.
        assertThatThrownBy(
                () -> h2UserMapper.insertOrUpdate(
                        h2UserList, ((sqlSession, h2User) -> h2UserMapper.selectById(h2User.getTestId()) == null)))
                .isExactlyInstanceOf(PersistenceException.class);
    }

    @Test
    void shouldUpdateExistingRecordWithSharedSession() {
        var id = IdWorker.getId();
        var h2UserList = List
                .of(new H2User(id, "testSaveOrUpdateBatchMapper4"), new H2User(id, "testSaveOrUpdateBatchMapper4-1"));
        var mapperMethod = new MybatisBatch.Method<H2User>(H2UserMapper.class);
        // 共享一个sqlSession,每次selectById都会刷新一下,第二条记录为update.
        var batchResults = h2UserMapper.insertOrUpdate(
                h2UserList, ((sqlSession, h2User) -> sqlSession
                        .selectList(mapperMethod.get("selectById").getStatementId(), h2User.getTestId()).isEmpty()));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.stream().flatMapToInt(r -> IntStream.of(r.getUpdateCounts())).count())
                .isEqualTo(h2UserList.size());
        assertThat(h2UserMapper.selectById(id).getName()).isEqualTo("testSaveOrUpdateBatchMapper4-1");
    }

    @Test
    void shouldSaveOrUpdateBatchWithSharedSession() {
        int batchSize = 10;
        List<H2User> h2UserList = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            h2UserList.add(new H2User(Long.valueOf(50000 + i), "test" + i));
        }
        MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
        List<BatchResult> batchResults = MybatisBatchUtils.saveOrUpdate(
                sqlSessionFactory, h2UserList, mapperMethod.insert(),
                ((sqlSession, h2User) -> sqlSession
                        .selectList(H2UserMapper.class.getName() + ".selectById", h2User.getTestId()).isEmpty()),
                mapperMethod.updateById());
        // 使用共享的sqlSession,等于每次都是刷新了,批次总结果集就等于数据大小了
        assertThat(batchResults.size()).isEqualTo(batchSize);
        for (BatchResult batchResult : batchResults) {
            assertThat(batchResult.getUpdateCounts().length).isEqualTo(1);
            assertThat(batchResult.getUpdateCounts()[0]).isEqualTo(1);
        }
    }

    @Test
    void shouldThrowOnDuplicateKeyInSaveOrUpdateBatch() {
        var id = IdWorker.getId();
        var h2UserList = List.of(new H2User(id, "testSaveOrUpdateBatch3"), new H2User(id, "testSaveOrUpdateBatch3-1"));
        var mapperMethod = new MybatisBatch.Method<H2User>(H2UserMapper.class);
        // 由于没有共享一个sqlSession,第二条记录selectById的时候第一个sqlSession的数据还没提交,会执行插入导致主键冲突.
        assertThatThrownBy(
                () -> MybatisBatchUtils.saveOrUpdate(
                        sqlSessionFactory, h2UserList, mapperMethod.insert(),
                        ((sqlSession, h2User) -> h2UserMapper.selectById(h2User.getTestId()) == null),
                        mapperMethod.updateById()))
                .isExactlyInstanceOf(PersistenceException.class);

    }
}

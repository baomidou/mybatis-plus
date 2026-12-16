package com.baomidou.mybatisplus.test.h2;

import com.baomidou.mybatisplus.core.batch.MybatisBatch;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.MybatisBatchUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.toolkit.SqlHelper;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.h2.config.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.config.MybatisPlusConfig;
import com.baomidou.mybatisplus.test.h2.entity.H2User;
import com.baomidou.mybatisplus.test.h2.entity.SuperEntity;
import com.baomidou.mybatisplus.test.h2.enums.AgeEnum;
import com.baomidou.mybatisplus.test.h2.mapper.H2UserMapper;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.executor.BatchResult;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 * @since 2018-06-05
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserMapperTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserMapperTest extends SpringDbTestSupport {

    static final String TABLE_PREFIX = "zz_mapper_";

    private static final String TABLE_NAME = TABLE_PREFIX + H2User.TABLE_NAME;

    private static final String NQQ = "聂秋秋";

    @Autowired
    protected H2UserMapper userMapper;

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Override
    protected List<String> tableSql() {
        return List.of(H2User.tableSql(TABLE_NAME));
    }

    @Override
    protected String tableDataSql() {
        return """
                DELETE FROM %1$s;
                INSERT INTO %1$s (test_id, name, age, test_type, version, deleted) VALUES
                    (101, 'Tomcat', 3, 1, 1, 0), (102, 'Jerry', 2, 2, 2, 0),
                    (103, 'Bob', 1, 3, 3, 0), (104, 'Joe', 1, 1, 4, 0),
                    (105, 'Tony', 3, 1, 5, 0), (106, 'Lily', 2, 2, 1, 0);
                """.formatted(TABLE_NAME);
    }

    @Test
    void shouldSaveBatchViaMapper() {
        var list = List.of(new H2User("秋秋1"), new H2User("秋秋2"));
        List<BatchResult> batchResults = userMapper.insert(list);
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.get(0).getUpdateCounts().length).isEqualTo(2);
    }

    @Test
    void shouldUpdateBatchViaMapper() {
        var list = List.of(new H2User("秋秋1"), new H2User("秋秋2"));
        userMapper.insert(list);
        for (H2User h2User : list) {
            h2User.setName("test" + 1);
        }
        List<BatchResult> batchResults = userMapper.updateById(list);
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
                assertThat(userMapper.selectById(h2User.getTestId())).isNull();
            }
        }
        transactionTemplate.execute(status -> {
            MybatisBatch.Method<H2User> mapperMethod = new MybatisBatch.Method<>(H2UserMapper.class);
            // 执行批量插入
            return MybatisBatchUtils.execute(sqlSessionFactory, h2UserList, mapperMethod.insert());
        });
        for (H2User h2User : h2UserList) {
            assertThat(userMapper.selectById(h2User.getTestId())).isNotNull();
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
                ((sqlSession, h2User) -> userMapper.selectById(h2User.getTestId()) == null), mapperMethod.updateById());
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
        List<BatchResult> batchResults = userMapper.insertOrUpdate(h2UserList);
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
        List<BatchResult> batchResults = userMapper.insertOrUpdate(
                h2UserList, ((sqlSession, h2User) -> userMapper.selectById(h2User.getTestId()) == null));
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
                () -> userMapper.insertOrUpdate(
                        h2UserList, ((sqlSession, h2User) -> userMapper.selectById(h2User.getTestId()) == null)))
                .isExactlyInstanceOf(PersistenceException.class);
    }

    @Test
    void shouldUpdateExistingRecordWithSharedSession() {
        var id = IdWorker.getId();
        var h2UserList = List
                .of(new H2User(id, "testSaveOrUpdateBatchMapper4"), new H2User(id, "testSaveOrUpdateBatchMapper4-1"));
        var mapperMethod = new MybatisBatch.Method<H2User>(H2UserMapper.class);
        // 共享一个sqlSession,每次selectById都会刷新一下,第二条记录为update.
        var batchResults = userMapper.insertOrUpdate(
                h2UserList, ((sqlSession, h2User) -> sqlSession
                        .selectList(mapperMethod.get("selectById").getStatementId(), h2User.getTestId()).isEmpty()));
        assertThat(SqlHelper.retBool(batchResults)).isTrue();
        assertThat(batchResults.stream().flatMapToInt(r -> IntStream.of(r.getUpdateCounts())).count())
                .isEqualTo(h2UserList.size());
        assertThat(userMapper.selectById(id).getName()).isEqualTo("testSaveOrUpdateBatchMapper4-1");
    }

    @Test
    void shouldRemoveByIds() {
        assertThat(userMapper.deleteByIds(List.of(666666661, "2"), false))
                .isEqualTo(userMapper.deleteByIds(List.of(666666661, "2")));
        H2User h2User = new H2User("testRemoveByIds");
        assertThat(userMapper.insert(h2User)).isEqualTo(1);
        assertThat(userMapper.deleteByIds(List.of(h2User))).isEqualTo(1);
        assertThat(userMapper.getById(h2User.getTestId()).getLastUpdatedDt()).isNotNull();
        h2User = new H2User("testRemoveByIds");
        assertThat(userMapper.insert(h2User)).isEqualTo(1);
        assertThat(userMapper.deleteByIds(List.of(h2User), false)).isEqualTo(1);
        assertThat(userMapper.getById(h2User.getTestId()).getLastUpdatedDt()).isNull();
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
                        ((sqlSession, h2User) -> userMapper.selectById(h2User.getTestId()) == null),
                        mapperMethod.updateById()))
                .isExactlyInstanceOf(PersistenceException.class);

    }

    @Test
    void crudTest() {
        H2User h2User = new H2User();
        h2User.setName(NQQ);
        h2User.setAge(AgeEnum.ONE);
        h2User.setDeleted(0);
        h2User.setDesc("这是一个不错的小伙子");
        h2User.setTestType(1);
        assertThat(userMapper.insert(h2User)).isEqualTo(1);

        assertThat(h2User.getTestId()).as("插入后主键应回填到实体").isNotNull();

        // 新增一条自定义 ID = 1 的测试删除数据
        h2User.setTestId(1L);
        h2User.setName("测试");
        userMapper.insert(h2User);
        for (int i = 0; i < 10; i++) {
            userMapper.insert(new H2User("mp" + i, AgeEnum.ONE));
        }
        assertThat(userMapper.deleteById(1L)).isEqualTo(1);

        Map<String, Object> map = new HashMap<>();
        map.put("name", "mp0");
        map.put("age", AgeEnum.ONE);

        // 根据 map 查询
        h2User = userMapper.selectByMap(map).get(0);
        assertThat(h2User.getAge()).isSameAs(AgeEnum.ONE);

        // 根据 map 删除
        assertThat(userMapper.deleteByMap(map)).isEqualTo(1);

        // 查询列表
        LambdaQueryWrapper<H2User> wrapper = new QueryWrapper<H2User>().lambda().like(H2User::getName, "mp");

        List<H2User> h2UserList = userMapper.selectList(wrapper);
        assertThat(CollectionUtils.isNotEmpty(h2UserList)).isTrue();

        // 查询总数
        long count = userMapper.selectCount(wrapper.clone());
        assertThat(count > 1).isTrue();

        // 批量删除
        assertThat(userMapper.deleteByIds(h2UserList.stream().map(SuperEntity::getTestId).collect(toList())))
                .isEqualTo(count);

        // 更新
        h2User = new H2User();
        h2User.setAge(AgeEnum.TWO);
        h2User.setDesc("测试置空");
        assertThat(userMapper.update(h2User, new QueryWrapper<H2User>().eq("name", NQQ))).isEqualTo(1);

        assertThat(userMapper.selectOne(new QueryWrapper<>(new H2User().setName(NQQ).setAge(AgeEnum.TWO))))
                .as("按名字和年龄能查到刚更新的那一行").isNotNull();

        h2User.setAge(AgeEnum.THREE);
        h2User.setDesc(null);
        assertThat(
                userMapper.update(
                        h2User,
                        new UpdateWrapper<H2User>().lambda().set(H2User::getDesc, "").eq(H2User::getName, "Jerry")) > 0)
                .isTrue();

        assertThat(userMapper.selectOne(new QueryWrapper<>(new H2User().setName(NQQ).setAge(AgeEnum.THREE))))
                .as("年龄改成 3 的是 Jerry 那行，NQQ 这行仍停在 2，按 3 查不到").isNull();

        assertThat(userMapper.insert(h2User)).isEqualTo(1);
        // 根据主键更新 age = 18
        h2User.setAge(AgeEnum.TWO);
        assertThat(userMapper.updateById(h2User)).isEqualTo(1);
        long testId = h2User.getTestId();
        // https://github.com/baomidou/mybatis-plus/issues/299
        assertThat(userMapper.updateById(new H2User() {

            {
                setTestId(testId);
                setAge(AgeEnum.TWO);
            }
        })).isEqualTo(1);
        // 查询一条记录
        assertThat(userMapper.selectList(new QueryWrapper<>(new H2User().setName("Joe").setTestType(1)))).isNotEmpty();

        // 分页查询
        IPage<H2User> h2UserPage = userMapper.selectPage(new Page<>(1, 10), null);
        assertThat(h2UserPage).as("分页查询不该返回 null").isNotNull();
        assertThat(h2UserPage.getRecords()).as("分页查询应当查到数据").isNotEmpty();
        assertThat(userMapper.selectPage(new Page<>(1, 10), new QueryWrapper<H2User>().orderByAsc("name"))).isNotNull();

        // 查询结果集，测试 lambda 对象后 QueryWrapper 是否参数继续传递
        QueryWrapper<H2User> qw = new QueryWrapper<>();
        qw.lambda().eq(H2User::getName, NQQ);
        List<Map<String, Object>> mapList = userMapper.selectMaps(qw);
        assertThat(CollectionUtils.isNotEmpty(userMapper.selectMaps(new QueryWrapper<>(new H2User().setTestType(3)))))
                .isTrue();

        // 测试自定义注入方法
        h2User.setDesc("");
        h2User.setTestDate(new Date());
        assertThat(userMapper.alwaysUpdateSomeColumnById(h2User) > 0).isTrue();
        assertThat(userMapper.selectById(h2User.getTestId()).getDesc()).isEqualTo("");
    }

    /**
     * 逻辑删除：delete 走 UPDATE 打 deleted 标记，MP 的查询自动过滤，裸 SQL 仍能读到该行。
     */
    @Test
    void delete() {
        H2User h2User = new H2User(IdWorker.getId(), "testDeleteLogic").setAge(AgeEnum.TWO);
        assertThat(userMapper.insert(h2User)).isEqualTo(1);
        QueryWrapper<H2User> wrapper = new QueryWrapper<>(new H2User().setAge(AgeEnum.TWO))
                .eq("name", "testDeleteLogic");
        // 实体只当参数容器，delete 的条件来自 wrapper 本身
        assertThat(userMapper.delete(wrapper)).isEqualTo(1);
        assertThat(userMapper.selectById(h2User.getTestId())).isNull();
        assertThat(userMapper.getById(h2User.getTestId())).isNotNull().satisfies(raw -> {
            assertThat(raw.getName()).isEqualTo("testDeleteLogic");
            assertThat(raw.getDeleted()).isEqualTo(1);
        });
    }

    @Test
    void sqlCommentTest() {
        // 名字带随机后缀，本用例独占这两行，count/list/page 的条数才能断言到确切值
        String name = "zz_sqlComment_" + UUID.randomUUID().toString().substring(0, 8);
        String nameNew = name + "_new";
        int insertCount = userMapper.insert(new H2User().setName(name).setAge(AgeEnum.ONE));
        assertThat(insertCount).isEqualTo(1);
        int updateCount = userMapper.update(
                new H2User(), new UpdateWrapper<H2User>().comment("updateUserName1").lambda()
                        .set(H2User::getName, nameNew).eq(H2User::getName, name));
        assertThat(updateCount).isEqualTo(1);
        H2User h2User = userMapper.selectOne(
                new QueryWrapper<H2User>().lambda().comment("getUserByUniqueName").eq(H2User::getName, nameNew));
        assertThat(h2User).isNotNull();
        LambdaQueryWrapper<H2User> queryWrapper = new QueryWrapper<H2User>().lambda().ge(H2User::getAge, 1)
                .eq(H2User::getName, nameNew);
        long userCount = userMapper.selectCount(queryWrapper.comment("getUserCount"));
        assertThat(userCount).as("带注释的 count 只命中本用例那一行").isEqualTo(1);
        List<H2User> h2UserList = userMapper.selectList(queryWrapper.comment("getUserList"));
        assertThat(h2UserList).as("带注释的 list 只命中本用例那一行").hasSize(1);
        IPage<H2User> h2UserIPage = userMapper.selectPage(new Page<>(1, 10), queryWrapper.comment("getUserPage"));
        assertThat(h2UserIPage.getRecords()).as("带注释的分页只命中本用例那一行").hasSize(1);
        assertThat(h2UserIPage.getTotal()).as("带注释的分页总数等于命中行数").isEqualTo(1);
        List<Map<String, Object>> selectMaps = userMapper.selectMaps(queryWrapper.comment("getUserMaps"));
        assertThat(selectMaps).as("带注释的 maps 只命中本用例那一行").hasSize(1);
        IPage<Map<String, Object>> selectMapsPage = userMapper
                .selectMapsPage(new Page<>(1, 10), queryWrapper.comment("getUserMapsPage"));
        assertThat(selectMapsPage.getRecords()).as("带注释的 maps 分页只命中本用例那一行").hasSize(1);
        List<Object> selectObjs = userMapper.selectObjs(queryWrapper.comment("getUserObjs"));
        assertThat(selectObjs).as("带注释的 objs 只命中本用例那一行").hasSize(1);
        // 带注释的删除语句同样要能执行，且只删掉本用例自己那一行
        assertThat(userMapper.delete(new QueryWrapper<H2User>().comment("deleteSqlCommentUser").eq("name", nameNew)))
                .as("带注释的删除只删掉本用例那一行").isEqualTo(1);
    }

    /**
     * 测试自定义注入的分页方法：分页插件按参数类型找 IPage，不看 @Param 名字， 参数位置调换或名字对不上照样分页；searchCount=false 时不查总数。
     */
    @Test
    void shouldPaginateWithCustomInjectedMethodAndSkipCount() {
        Page<H2User> page = new Page<>();
        IPage<H2User> result = userMapper.testPage1(new H2User(), page);
        // 分页结果原地写回传入的 page，返回值就是它
        assertThat(result).isSameAs(page);
        assertThat(result.getSize()).isEqualTo(10L);
        assertThat(result.getRecords()).hasSize((int) Math.min(result.getSize(), result.getTotal()));
        assertThat(result.getPages()).isEqualTo((result.getTotal() + result.getSize() - 1) / result.getSize());

        Page<H2User> firstPage = new Page<>(1, 3);
        Page<H2User> secondPage = new Page<>(2, 3);
        // testPage2 的 IPage 挂在 @Param("user") 上，"page" 反而是实体参数
        assertThat(userMapper.testPage2(secondPage, new H2User())).isSameAs(secondPage);
        userMapper.testPage1(new H2User(), firstPage);
        assertThat(secondPage.getRecords()).hasSize(3);
        List<Long> firstIds = firstPage.getRecords().stream().map(H2User::getTestId).collect(toList());
        List<Long> secondIds = secondPage.getRecords().stream().map(H2User::getTestId).collect(toList());
        // 主键不重叠才说明 offset 真的加上了
        assertThat(firstIds).isNotEmpty().doesNotContainAnyElementsOf(secondIds);

        Page<H2User> noCount = new Page<>(1, 3, false);
        userMapper.testPage1(new H2User(), noCount);
        assertThat(noCount.getRecords()).hasSize(3);
        assertThat(noCount.getTotal()).as("searchCount=false 不该发 count 语句").isZero();
    }

    @Test
    void shouldSaveOrUpdateViaMapper() {
        var h2User = new H2User();
        userMapper.insertOrUpdate(h2User);
        assertThat(h2User.getTestId()).isNotNull();
        assertThat(h2User.getLastUpdatedDt()).isNull();
        h2User.setName("test");
        userMapper.insertOrUpdate(h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();
    }

}

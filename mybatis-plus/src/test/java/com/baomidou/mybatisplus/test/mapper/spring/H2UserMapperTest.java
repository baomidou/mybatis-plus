package com.baomidou.mybatisplus.test.mapper.spring;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.H2UserMapper;
import com.baomidou.mybatisplus.test.h2.SuperEntity;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.*;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserMapperTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserMapperTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_mapper_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    private static final String NQQ = "聂秋秋";

    @Test
    void shouldInsertUser() {
        String name = "自定义insert";
        int version = 1;
        int row = userService.myInsert(name, version);
        assertThat(row).isEqualTo(1);
    }

    @Test
    void shouldInsertObjectWithParam() {
        String name = "自定义insert带Param注解";
        int version = 1;
        int row = userService.myInsertWithParam(name, version);
        assertThat(row).isEqualTo(1);
    }

    @Test
    void shouldInsertObjectWithoutParam() {
        String name = "自定义insert带Param注解";
        int version = 1;
        int row = userService.myInsertWithoutParam(name, version);
        assertThat(row).isEqualTo(1);
    }

    @Test
    void shouldHandleResultSet() {
        BaseMapper<H2User> baseMapper = userService.getBaseMapper();
        Page<H2User> page = new Page<>(1, 1000000);
        List<H2User> rows = baseMapper.selectList(page, Wrappers.emptyWrapper());
        List<Long> ids = new ArrayList<>();
        // 流式回调逐行收集的结果必须和普通分页查出来的一模一样
        baseMapper.selectList(
                page, Wrappers.emptyWrapper(), resultContext -> ids.add(resultContext.getResultObject().getTestId()));
        assertThat(ids).containsExactlyElementsOf(rows.stream().map(H2User::getTestId).toList());

        int[] visited = new int[1];
        baseMapper.selectByIds(ids, resultContext -> visited[0]++);
        assertThat(visited[0]).isEqualTo(ids.size());

        visited[0] = 0;
        baseMapper.selectObjs(Wrappers.emptyWrapper(), (ResultHandler<Long>) resultContext -> visited[0]++);
        assertThat(visited[0]).isEqualTo(rows.size());

        visited[0] = 0;
        baseMapper.selectByMap(new HashMap<>(), resultContext -> visited[0]++);
        assertThat(visited[0]).isEqualTo(rows.size());

        visited[0] = 0;
        baseMapper.selectMaps(Page.of(1, 100000), Wrappers.emptyWrapper(), resultContext -> visited[0]++);
        assertThat(visited[0]).isEqualTo(rows.size());

        visited[0] = 0;
        baseMapper.selectMaps(Wrappers.emptyWrapper(), resultContext -> visited[0]++);
        assertThat(visited[0]).isEqualTo(rows.size());
    }

    @Test
    void shouldSelectOne() {
        assertThat(userService.list().size() > 2).isTrue();
        assertThatThrownBy(() -> userService.getBaseMapper().selectOne(Wrappers.emptyWrapper()))
                .isInstanceOf(TooManyResultsException.class);
        assertThat(userService.getBaseMapper().selectOne(Wrappers.emptyWrapper(), false)).isNotNull();
    }

    @Test
    @Transactional
    void shouldSelectUsersWithCursor() throws IOException {
        // 使用 try-with-resources 确保 Cursor 被正确关闭
        // 注意：必须添加 @Transactional 注解，保证 SqlSession 在迭代期间保持打开状态
        LambdaQueryWrapper<H2User> lqw = Wrappers.<H2User>lambdaQuery().eq(H2User::getAge, 3);
        try (Cursor<H2User> cursor = userService.getBaseMapper().selectWithCursor(lqw)) {

            // 遍历游标，逐条处理数据
            Iterator<H2User> iterator = cursor.iterator();
            while (iterator.hasNext()) {
                iterator.next();
            }
        }

        assertThatThrownBy(() -> userService.getBaseMapper().selectOne(lqw))
                .isInstanceOf(TooManyResultsException.class);
    }

    @Test
    void selectOneRowBoundsDoesNotPoisonLocalCache() {
        QueryWrapper<H2User> query = Wrappers.<H2User>query().orderByAsc("test_id");
        try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
            H2UserMapper mapper = sqlSession.getMapper(H2UserMapper.class);
            assertThat(mapper.selectOne(query, false)).isNotNull();
            assertThat(mapper.selectList(query)).hasSizeGreaterThan(2);
        }
    }

    @Test
    void selectOneRowBoundsDoesNotPoisonLocalCacheWhenThrowing() {
        QueryWrapper<H2User> query = Wrappers.<H2User>query().orderByAsc("test_id");
        try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
            H2UserMapper mapper = sqlSession.getMapper(H2UserMapper.class);
            assertThatThrownBy(() -> mapper.selectOne(query)).isInstanceOf(TooManyResultsException.class);
            assertThat(mapper.selectList(query)).hasSizeGreaterThan(2);
        }
    }

    @Test
    void selectOneRowBoundsPreservesExistingLocalCache() {
        QueryWrapper<H2User> query = Wrappers.<H2User>query().orderByAsc("test_id");
        try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
            H2UserMapper mapper = sqlSession.getMapper(H2UserMapper.class);
            List<H2User> cached = mapper.selectList(query);
            assertThat(cached).hasSizeGreaterThan(2);
            H2User unrelated = mapper.selectById(cached.get(0).getTestId());
            mapper.selectOne(query, false);
            assertThat(mapper.selectList(query)).isSameAs(cached);
            assertThat(mapper.selectById(cached.get(0).getTestId())).isSameAs(unrelated);
            assertThatThrownBy(() -> mapper.selectOne(query)).isInstanceOf(TooManyResultsException.class);
            assertThat(mapper.selectList(query)).isSameAs(cached);
        }
    }

    @Test
    void shouldRemoveByIds() {
        assertThat(h2UserMapper.deleteByIds(List.of(666666661, "2"), false))
                .isEqualTo(h2UserMapper.deleteByIds(List.of(666666661, "2")));
        H2User h2User = new H2User("testRemoveByIds");
        assertThat(h2UserMapper.insert(h2User)).isEqualTo(1);
        assertThat(h2UserMapper.deleteByIds(List.of(h2User))).isEqualTo(1);
        assertThat(h2UserMapper.getById(h2User.getTestId()).getLastUpdatedDt()).isNotNull();
        h2User = new H2User("testRemoveByIds");
        assertThat(h2UserMapper.insert(h2User)).isEqualTo(1);
        assertThat(h2UserMapper.deleteByIds(List.of(h2User), false)).isEqualTo(1);
        assertThat(h2UserMapper.getById(h2User.getTestId()).getLastUpdatedDt()).isNull();
    }

    @Test
    void shouldCrudWithMapper() {
        H2User h2User = new H2User();
        h2User.setName(NQQ);
        h2User.setAge(AgeEnum.ONE);
        h2User.setDeleted(0);
        h2User.setDesc("这是一个不错的小伙子");
        h2User.setTestType(1);
        assertThat(h2UserMapper.insert(h2User)).isEqualTo(1);

        assertThat(h2User.getTestId()).as("插入后主键应回填到实体").isNotNull();

        // 新增一条自定义 ID = 1 的测试删除数据
        h2User.setTestId(1L);
        h2User.setName("测试");
        h2UserMapper.insert(h2User);
        for (int i = 0; i < 10; i++) {
            h2UserMapper.insert(new H2User("mp" + i, AgeEnum.ONE));
        }
        assertThat(h2UserMapper.deleteById(1L)).isEqualTo(1);

        Map<String, Object> map = new HashMap<>();
        map.put("name", "mp0");
        map.put("age", AgeEnum.ONE);

        // 根据 map 查询
        h2User = h2UserMapper.selectByMap(map).get(0);
        assertThat(h2User.getAge()).isSameAs(AgeEnum.ONE);

        // 根据 map 删除
        assertThat(h2UserMapper.deleteByMap(map)).isEqualTo(1);

        // 查询列表
        LambdaQueryWrapper<H2User> wrapper = new QueryWrapper<H2User>().lambda().like(H2User::getName, "mp");

        List<H2User> h2UserList = h2UserMapper.selectList(wrapper);
        assertThat(CollectionUtils.isNotEmpty(h2UserList)).isTrue();

        // 查询总数
        long count = h2UserMapper.selectCount(wrapper.clone());
        assertThat(count > 1).isTrue();

        // 批量删除
        assertThat(h2UserMapper.deleteByIds(h2UserList.stream().map(SuperEntity::getTestId).collect(toList())))
                .isEqualTo(count);

        // 更新
        h2User = new H2User();
        h2User.setAge(AgeEnum.TWO);
        h2User.setDesc("测试置空");
        assertThat(h2UserMapper.update(h2User, new QueryWrapper<H2User>().eq("name", NQQ))).isEqualTo(1);

        assertThat(h2UserMapper.selectOne(new QueryWrapper<>(new H2User().setName(NQQ).setAge(AgeEnum.TWO))))
                .as("按名字和年龄能查到刚更新的那一行").isNotNull();

        h2User.setAge(AgeEnum.THREE);
        h2User.setDesc(null);
        assertThat(
                h2UserMapper.update(
                        h2User,
                        new UpdateWrapper<H2User>().lambda().set(H2User::getDesc, "").eq(H2User::getName, "Jerry")) > 0)
                .isTrue();

        assertThat(h2UserMapper.selectOne(new QueryWrapper<>(new H2User().setName(NQQ).setAge(AgeEnum.THREE))))
                .as("年龄改成 3 的是 Jerry 那行，NQQ 这行仍停在 2，按 3 查不到").isNull();

        assertThat(h2UserMapper.insert(h2User)).isEqualTo(1);
        // 根据主键更新 age = 18
        h2User.setAge(AgeEnum.TWO);
        assertThat(h2UserMapper.updateById(h2User)).isEqualTo(1);
        long testId = h2User.getTestId();
        // https://github.com/baomidou/mybatis-plus/issues/299
        assertThat(h2UserMapper.updateById(new H2User() {

            {
                setTestId(testId);
                setAge(AgeEnum.TWO);
            }
        })).isEqualTo(1);
        // 查询一条记录
        assertThat(h2UserMapper.selectList(new QueryWrapper<>(new H2User().setName("Joe").setTestType(1))))
                .isNotEmpty();

        // 分页查询
        IPage<H2User> h2UserPage = h2UserMapper.selectPage(new Page<>(1, 10), null);
        assertThat(h2UserPage).as("分页查询不该返回 null").isNotNull();
        assertThat(h2UserPage.getRecords()).as("分页查询应当查到数据").isNotEmpty();
        assertThat(h2UserMapper.selectPage(new Page<>(1, 10), new QueryWrapper<H2User>().orderByAsc("name")))
                .isNotNull();

        // 查询结果集，测试 lambda 对象后 QueryWrapper 是否参数继续传递
        QueryWrapper<H2User> qw = new QueryWrapper<>();
        qw.lambda().eq(H2User::getName, NQQ);
        List<Map<String, Object>> mapList = h2UserMapper.selectMaps(qw);
        assertThat(CollectionUtils.isNotEmpty(h2UserMapper.selectMaps(new QueryWrapper<>(new H2User().setTestType(3)))))
                .isTrue();

        // 测试自定义注入方法
        h2User.setDesc("");
        h2User.setTestDate(new Date());
        assertThat(h2UserMapper.alwaysUpdateSomeColumnById(h2User) > 0).isTrue();
        assertThat(h2UserMapper.selectById(h2User.getTestId()).getDesc()).isEqualTo("");
    }

    /**
     * 逻辑删除：delete 走 UPDATE 打 deleted 标记，MP 的查询自动过滤，裸 SQL 仍能读到该行。
     */
    @Test
    void shouldLogicDeleteWithWrapper() {
        H2User h2User = new H2User(IdWorker.getId(), "testDeleteLogic").setAge(AgeEnum.TWO);
        assertThat(h2UserMapper.insert(h2User)).isEqualTo(1);
        QueryWrapper<H2User> wrapper = new QueryWrapper<>(new H2User().setAge(AgeEnum.TWO))
                .eq("name", "testDeleteLogic");
        // 实体只当参数容器，delete 的条件来自 wrapper 本身
        assertThat(h2UserMapper.delete(wrapper)).isEqualTo(1);
        assertThat(h2UserMapper.selectById(h2User.getTestId())).isNull();
        assertThat(h2UserMapper.getById(h2User.getTestId())).isNotNull().satisfies(raw -> {
            assertThat(raw.getName()).isEqualTo("testDeleteLogic");
            assertThat(raw.getDeleted()).isEqualTo(1);
        });
    }

    @Test
    void shouldKeepSqlComment() {
        // 名字带随机后缀，本用例独占这两行，count/list/page 的条数才能断言到确切值
        String name = "zz_sqlComment_" + UUID.randomUUID().toString().substring(0, 8);
        String nameNew = name + "_new";
        int insertCount = h2UserMapper.insert(new H2User().setName(name).setAge(AgeEnum.ONE));
        assertThat(insertCount).isEqualTo(1);
        int updateCount = h2UserMapper.update(
                new H2User(), new UpdateWrapper<H2User>().comment("updateUserName1").lambda()
                        .set(H2User::getName, nameNew).eq(H2User::getName, name));
        assertThat(updateCount).isEqualTo(1);
        H2User h2User = h2UserMapper.selectOne(
                new QueryWrapper<H2User>().lambda().comment("getUserByUniqueName").eq(H2User::getName, nameNew));
        assertThat(h2User).isNotNull();
        LambdaQueryWrapper<H2User> queryWrapper = new QueryWrapper<H2User>().lambda().ge(H2User::getAge, 1)
                .eq(H2User::getName, nameNew);
        long userCount = h2UserMapper.selectCount(queryWrapper.comment("getUserCount"));
        assertThat(userCount).as("带注释的 count 只命中本用例那一行").isEqualTo(1);
        List<H2User> h2UserList = h2UserMapper.selectList(queryWrapper.comment("getUserList"));
        assertThat(h2UserList).as("带注释的 list 只命中本用例那一行").hasSize(1);
        IPage<H2User> h2UserIPage = h2UserMapper.selectPage(new Page<>(1, 10), queryWrapper.comment("getUserPage"));
        assertThat(h2UserIPage.getRecords()).as("带注释的分页只命中本用例那一行").hasSize(1);
        assertThat(h2UserIPage.getTotal()).as("带注释的分页总数等于命中行数").isEqualTo(1);
        List<Map<String, Object>> selectMaps = h2UserMapper.selectMaps(queryWrapper.comment("getUserMaps"));
        assertThat(selectMaps).as("带注释的 maps 只命中本用例那一行").hasSize(1);
        IPage<Map<String, Object>> selectMapsPage = h2UserMapper
                .selectMapsPage(new Page<>(1, 10), queryWrapper.comment("getUserMapsPage"));
        assertThat(selectMapsPage.getRecords()).as("带注释的 maps 分页只命中本用例那一行").hasSize(1);
        List<Object> selectObjs = h2UserMapper.selectObjs(queryWrapper.comment("getUserObjs"));
        assertThat(selectObjs).as("带注释的 objs 只命中本用例那一行").hasSize(1);
        // 带注释的删除语句同样要能执行，且只删掉本用例自己那一行
        assertThat(h2UserMapper.delete(new QueryWrapper<H2User>().comment("deleteSqlCommentUser").eq("name", nameNew)))
                .as("带注释的删除只删掉本用例那一行").isEqualTo(1);
    }

    @Test
    void shouldSaveOrUpdateViaMapper() {
        var h2User = new H2User();
        h2UserMapper.insertOrUpdate(h2User);
        assertThat(h2User.getTestId()).isNotNull();
        assertThat(h2User.getLastUpdatedDt()).isNull();
        h2User.setName("test");
        h2UserMapper.insertOrUpdate(h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();
    }
}

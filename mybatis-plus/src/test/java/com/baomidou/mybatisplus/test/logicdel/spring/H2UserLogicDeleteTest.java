package com.baomidou.mybatisplus.test.logicdel.spring;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.H2UserMapper;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.*;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserLogicDeleteTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserLogicDeleteTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_logic_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldLogicDeleteWithFill() {
        H2User h2User = new H2User("逻辑删除(根据ID)不填充", AgeEnum.TWO);
        userService.save(h2User);
        userService.removeById(h2User.getTestId());
        assertThat(h2User.getLastUpdatedDt()).isNull();
        h2User = new H2User("测试逻辑(根据实体)删除填充", AgeEnum.TWO);
        userService.save(h2User);
        userService.removeById(h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();
    }

    @Test
    void shouldRemoveEntity() {
        //不报错即可，无需关注返回值
        H2User h2User = new H2User(12L, "test");
        //        userService.removeById((short) 100);
        //        userService.removeById(100.00);
        //        userService.removeById((float) 100);
        //        userService.removeById(100);
        userService.removeById(100000L);
        //        userService.removeById(new BigDecimal("100"));
        //        userService.removeById("100000");
        userService.removeById(h2User);
        userService.removeByIds(Arrays.asList(10000L, h2User));
        userService.removeByIds(Arrays.asList(10000L, h2User), false);
        h2User = new H2User("test");
        H2UserMapper h2UserMapper = (H2UserMapper) userService.getBaseMapper();
        h2UserMapper.insert(h2User);
        h2UserMapper.deleteById(h2User.getTestId());
        h2User = h2UserMapper.getById(h2User.getTestId());
        assertThat(h2User.getLastUpdatedDt()).isNotNull();

        h2User = new H2User("test");
        h2UserMapper.insert(h2User);
        h2UserMapper.deleteById(h2User.getTestId(), false);
        h2User = h2UserMapper.getById(h2User.getTestId());
        assertThat(h2User.getLastUpdatedDt()).isNull();

        h2User = new H2User("test");
        h2UserMapper.insert(h2User);
        h2UserMapper.deleteById(String.valueOf(h2User.getTestId()));
        h2User = h2UserMapper.getById(h2User.getTestId());
        assertThat(h2User.getLastUpdatedDt()).isNotNull();
    }

    @Test
    void shouldDeleteByFill() {
        // 共享内存库，只碰自己插入的行，收尾全部逻辑删除，别的用例查不到。
        String own = "deleteByFill-";

        H2User byId = insertUser(own + "byId");
        assertThat(columnOf(byId.getTestId(), "deleted")).as("新行处于未删除状态，后面的 WHERE deleted=0 才拦得住").isEqualTo(0);
        assertThat(userService.removeById(byId.getTestId(), true)).as("useFill=true 会先把 id 包成一个新实体再删，才走得到填充分支")
                .isTrue();
        assertThat(columnOf(byId.getTestId(), "deleted")).isEqualTo(1);
        assertThat(columnOf(byId.getTestId(), "last_updated_dt")).as("走填充分支就写时间戳").isNotNull();
        assertThat(userService.removeById(byId.getTestId(), true)).as("已删除的行被 deleted=0 挡在外面，逻辑删除幂等").isFalse();

        H2User noFill = insertUser(own + "noFill");
        assertThat(userService.removeById(noFill.getTestId(), false)).isTrue();
        assertThat(columnOf(noFill.getTestId(), "deleted")).isEqualTo(1);
        assertThat(columnOf(noFill.getTestId(), "last_updated_dt"))
                .as("useFill=false 把原始 id 直接交给 SQL，参数不是实体，填充那段 set 整个被跳过").isNull();

        H2User stringId = insertUser(own + "stringId");
        assertThat(userService.removeById(String.valueOf(stringId.getTestId()), true)).as("主键是 Long，传字符串照样被转成主键类型")
                .isTrue();
        assertThat(columnOf(stringId.getTestId(), "last_updated_dt")).isNotNull();

        H2User entityArg = insertUser(own + "entityArg");
        assertThat(userService.removeById(entityArg, false)).as("入参是实体时 useFill 不参与判断，实体自己就是填充目标").isTrue();
        assertThat(entityArg.getLastUpdatedDt()).as("填充改写的就是传进来的那个对象").isNotNull();
        assertThat(columnOf(entityArg.getTestId(), "last_updated_dt")).isNotNull();

        assertThat(userService.removeById(IdWorker.getId())).as("库里没有这个主键，影响 0 行").isFalse();
    }

    @Test
    void shouldRemoveBatchByIdsWithFill() {
        // name 列只有 VARCHAR(30)，前缀留短一点
        String own = "bDel-";
        H2User batchId = insertUser(own + "batchId");
        H2User batchEntity = insertUser(own + "batchEntity");
        assertThat(userService.removeByIds(Arrays.asList(batchId.getTestId(), batchEntity))).as("列表里 id 和实体混着放也能删")
                .isTrue();
        assertThat(columnOf(batchId.getTestId(), "deleted")).isEqualTo(1);
        assertThat(columnOf(batchId.getTestId(), "last_updated_dt")).as("批量 useFill=true 挂一个空实体当填充目标，整行一起填")
                .isNotNull();
        assertThat(columnOf(batchEntity.getTestId(), "last_updated_dt")).isNotNull();
        assertThat(batchEntity.getLastUpdatedDt()).as("列表里的实体也会被送去填充，只是落库取的是框架追加的那个填充目标").isNotNull();

        H2User batchNoFillId = insertUser(own + "batchNoFillId");
        H2User batchNoFillEntity = insertUser(own + "batchNoFillEntity");
        assertThat(
                userService.removeByIds(
                        Arrays.asList(batchNoFillId.getTestId(), batchNoFillEntity, IdWorker.getId()), false))
                .as("列表里混一个不存在的主键也不会报错").isTrue();
        assertThat(columnOf(batchNoFillId.getTestId(), "deleted")).isEqualTo(1);
        assertThat(columnOf(batchNoFillId.getTestId(), "last_updated_dt")).as("批量 useFill=false 不挂填充目标，只写 deleted")
                .isNull();
        assertThat(columnOf(batchNoFillEntity.getTestId(), "last_updated_dt")).isNull();
        assertThat(batchNoFillEntity.getLastUpdatedDt()).as("对象仍会被填充器改写，useFill=false 省掉的只是 SQL 里那段 set").isNotNull();
    }
}

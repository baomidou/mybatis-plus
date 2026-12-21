package com.baomidou.mybatisplus.test.fill.spring;

import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserFillTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserFillTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_fill_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldFillOnInsert() {
        H2User h2User;
        h2User = new H2User("insertFillByCustomMethod1", AgeEnum.ONE);
        h2StudentMapper.insertFillByCustomMethod1(h2User);
        assertThat(h2User.getTestType()).isNotNull();

        h2User = new H2User("insertFillByCustomMethod2", AgeEnum.ONE);
        h2StudentMapper.insertFillByCustomMethod2(h2User);
        assertThat(h2User.getTestType()).isNotNull();

        h2User = new H2User("insertFillByCustomMethod3", AgeEnum.ONE);
        h2StudentMapper.insertFillByCustomMethod3(h2User, "fillByCustomMethod3");
        assertThat(h2User.getTestType()).isNotNull();

        List<H2User> list;
        list = Arrays.asList(
                new H2User("insertFillByCustomMethod4-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod4-2", AgeEnum.ONE));
        h2StudentMapper.insertFillByCustomMethod4(list);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        list = Arrays.asList(
                new H2User("insertFillByCustomMethod5-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod5-2", AgeEnum.ONE));
        h2StudentMapper.insertFillByCustomMethod5(list);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        list = Arrays.asList(
                new H2User("insertFillByCustomMethod6-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod6-2", AgeEnum.ONE));
        h2StudentMapper.insertFillByCustomMethod6(list);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        list = Arrays.asList(
                new H2User("insertFillByCustomMethod7-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod7-2", AgeEnum.ONE));
        h2StudentMapper.insertFillByCustomMethod7(list);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        H2User[] h2Users;
        h2Users = new H2User[]{new H2User("insertFillByCustomMethod8-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod8-2", AgeEnum.ONE)};
        h2StudentMapper.insertFillByCustomMethod8(h2Users);
        Arrays.stream(h2Users).forEach(user -> assertThat(user.getTestType()).isNotNull());

        h2Users = new H2User[]{new H2User("insertFillByCustomMethod9-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod9-2", AgeEnum.ONE)};
        h2StudentMapper.insertFillByCustomMethod9(h2Users);
        Arrays.stream(h2Users).forEach(user -> assertThat(user.getTestType()).isNotNull());

        Map<String, Object> map;
        h2User = new H2User("insertFillByCustomMethod10", AgeEnum.ONE);
        map = new HashMap<>();
        map.put("et", h2User);
        h2StudentMapper.insertFillByCustomMethod10(map);
        assertThat(h2User.getTestType()).isNotNull();

        list = Arrays.asList(
                new H2User("insertFillByCustomMethod11-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod11-2", AgeEnum.ONE));
        map = new HashMap<>();
        map.put("list", list);
        h2StudentMapper.insertFillByCustomMethod11(map);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        list = Arrays.asList(
                new H2User("insertFillByCustomMethod12-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod12-2", AgeEnum.ONE));
        map = new HashMap<>();
        map.put("coll", list);
        h2StudentMapper.insertFillByCustomMethod12(map);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());

        h2Users = new H2User[]{new H2User("insertFillByCustomMethod13-1", AgeEnum.ONE),
                new H2User("insertFillByCustomMethod13-2", AgeEnum.ONE)};
        map = new HashMap<>();
        map.put("array", h2Users);
        h2StudentMapper.insertFillByCustomMethod13(map);
        list.forEach(user -> assertThat(user.getTestType()).isNotNull());
    }

    @Test
    void shouldFillOnUpdate() {
        Map<String, Object> map;
        H2User h2User;
        h2User = new H2User();
        map = new HashMap<>();
        map.put("et", h2User);
        map.put("list", Arrays.asList(1L, 2L, 3L));
        h2StudentMapper.updateFillByCustomMethod1(map);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();

        h2User = new H2User();
        h2StudentMapper.updateFillByCustomMethod2(Arrays.asList(1L, 2L, 3L), h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();

        h2User = new H2User();
        h2StudentMapper.updateFillByCustomMethod3(Arrays.asList(1L, 2L, 3L), h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();

        h2User = new H2User();
        h2StudentMapper.updateFillByCustomMethod4(Arrays.asList(1L, 2L, 3L), h2User);
        assertThat(h2User.getLastUpdatedDt()).isNotNull();

    }
}

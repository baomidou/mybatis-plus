package com.baomidou.mybatisplus.test.service.spring;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.spring.AbstractH2UserSpringSupport;
import com.baomidou.mybatisplus.test.h2.spring.H2SpringConfig;
import com.baomidou.mybatisplus.test.h2.spring.MybatisPlusConfig;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserServiceTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserServiceTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_service_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldQueryByServiceImplInnerLambda() {
        H2User tomcat = userService.lambdaQuery().eq(H2User::getName, "Tomcat").one();
        assertThat(tomcat).isNotNull();
        assertThat(userService.lambdaQuery().like(H2User::getName, "a").count().longValue()).isNotEqualTo(0L);

        List<H2User> users = userService.lambdaQuery().like(H2User::getName, "T").ne(H2User::getAge, AgeEnum.TWO)
                .ge(H2User::getVersion, 1).isNull(H2User::getPrice).list();
        assertThat(users.isEmpty()).isTrue();
    }

    @Test
    void shouldChainQueryByService() {
        H2User tomcat = userService.query().eq("name", "Tomcat").one();
        assertThat(tomcat).as("tomcat should not be null").isNotNull();
        userService.query().nested(i -> i.eq("name", "Tomcat")).list();
        userService.lambdaUpdate().set(H2User::getName, "Tom").eq(H2User::getName, "Tomcat").update();
    }

    @Test
    void shouldSetEntityInServiceImplInnerLambdaQueryConstructor() {
        H2User condition = new H2User();
        condition.setName("Tomcat");
        H2User user = userService.lambdaQuery(condition).one();
        assertThat(user).isNotNull();
        assertThat(user.getName()).isEqualTo("Tomcat");
        H2User h2User = userService.lambdaQuery().setEntity(condition).one();
        assertThat(h2User).isNotNull();
        assertThat(h2User.getName()).isEqualTo("Tomcat");
    }

    @Test
    void shouldGetOptionalByIdViaService() {
        H2User user = new H2User(1L, "Evan");
        userService.save(user);
        Optional<H2User> optional = userService.getOptById(1L);
        assertThat(optional).isPresent();
        assertThat(optional.get().getTestId()).isEqualTo(1L);
        assertThat(optional.get().getName()).isEqualTo("Evan");
    }

    @Test
    void shouldGetOneOptionalViaService() {
        String name = "DavidOpt";
        // 查不到时是空 Optional，不是异常也不是 null
        assertThat(userService.getOneOpt(Wrappers.<H2User>lambdaQuery().eq(H2User::getName, name))).isEmpty();
        userService.save(new H2User(name, AgeEnum.ONE));
        Optional<H2User> optional = userService.getOneOpt(Wrappers.<H2User>lambdaQuery().eq(H2User::getName, name));
        assertThat(optional).isPresent();
        assertThat(optional.get().getName()).isEqualTo(name);
    }

    @Test
    void shouldThrowWhenGetOneOptExceedsLimit() {
        // 种子行里没有名字含 "tes" 的，自己插两行才有"命中多行"可测；这两行由 @AfterEach 按未知主键清掉
        userService.save(new H2User("zz_tes_a" + testUuid, AgeEnum.ONE));
        userService.save(new H2User("zz_tes_b" + testUuid, AgeEnum.ONE));

        assertThat(userService.getOneOpt(new LambdaQueryWrapper<H2User>().eq(H2User::getName, "test1"), false))
                .as("查不到时返回空 Optional，不抛异常").isEmpty();

        assertThat(userService.getOneOpt(new LambdaQueryWrapper<H2User>().eq(H2User::getName, "test"), false))
                .as("查不到时返回空 Optional，不抛异常").isEmpty();

        // 异常情况
        assertThatThrownBy(() -> userService.getOneOpt(Wrappers.<H2User>lambdaQuery().like(H2User::getName, "tes")))
                .isInstanceOf(TooManyResultsException.class);
    }

    @Test
    void shouldSelectObjs() {
        for (Object o : userService.listObjs()) {
            assertThat(o.getClass()).isEqualTo(Long.class);
        }
        assertThat(userService.<Long>listObjs()).isNotEmpty();
    }
}

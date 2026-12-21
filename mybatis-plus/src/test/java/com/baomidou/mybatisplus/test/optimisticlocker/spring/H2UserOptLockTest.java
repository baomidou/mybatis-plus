package com.baomidou.mybatisplus.test.optimisticlocker.spring;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Mybatis Plus H2 Junit Test
 *
 * @author hubin
 */
@SpringJUnitConfig(H2SpringConfig.class)
@TestPropertySource(properties = MybatisPlusConfig.TABLE_PREFIX_PROPERTY + "=" + H2UserOptLockTest.TABLE_PREFIX)
@DirtiesContext
@Tag("integration")
class H2UserOptLockTest extends AbstractH2UserSpringSupport {

    static final String TABLE_PREFIX = "zz_optlock_";

    @Override
    protected String tablePrefix() {
        return TABLE_PREFIX;
    }

    @Test
    void shouldUpdateByIdWithOptLock() {
        Long id = 991L;
        H2User user = new H2User();
        user.setTestId(id);
        user.setName("991");
        user.setAge(AgeEnum.ONE);
        user.setPrice(BigDecimal.TEN);
        user.setDesc("asdf");
        user.setTestType(1);
        user.setVersion(1);
        final LocalDateTime dateTime = LocalDateTime.of(2024, 3, 29, 10, 0, 0);
        user.setCreatedDt(dateTime);
        userService.save(user);

        H2User userDB = userService.getById(id);
        assertThat(userDB.getVersion().intValue()).isEqualTo(1);
        assertThat(userDB.getCreatedDt().compareTo(dateTime)).isEqualTo(0);

        userDB.setName("992");
        userDB.setCreatedDt(dateTime);
        userService.updateById(userDB);
        assertThat(userDB.getVersion().intValue()).as("updated version value should be updated to entity").isEqualTo(2);

        userDB = userService.getById(id);
        assertThat(userDB.getVersion().intValue()).isEqualTo(2);
        assertThat(userDB.getName()).isEqualTo("992");
        userDB.setCreatedDt(LocalDateTime.now());
        userService.updateById(userDB);
        userService.lambdaUpdate().set(H2User::getAge, AgeEnum.THREE).eq(H2User::getTestId, id).update();
    }

    @Test
    void shouldUpdateByWrapperWithOptLock() {
        H2User userInsert = new H2User();
        userInsert.setName("zz_optLockerEw_" + testUuid);
        userInsert.setAge(AgeEnum.THREE);
        userInsert.setPrice(BigDecimal.TEN);
        userInsert.setDesc("asdf");
        userInsert.setTestType(1);
        userInsert.setVersion(99);
        userService.save(userInsert);

        QueryWrapper<H2User> ew = new QueryWrapper<>();
        ew.ge("age", AgeEnum.TWO.getValue());
        Long id99 = null;
        for (H2User u : userService.list(ew)) {
            if (u.getVersion() != null && u.getVersion() == 99) {
                id99 = u.getTestId();
            }
        }
        userService.update(new H2User().setPrice(BigDecimal.TEN).setVersion(99), ew);
        ew = new QueryWrapper<>();
        ew.ge("age", AgeEnum.TWO.getValue());
        for (H2User u : userService.list(ew)) {
            if (u.getTestId().equals(id99)) {
                assertThat(u.getVersion().intValue()).as("optLocker should update version+=1").isEqualTo(100);
            }
        }
    }

    @Test
    void shouldHandleOptLockWhenWrapperIsNull() {
        H2User userInsert = new H2User();
        userInsert.setName("zz_optLockerNull_" + testUuid);
        userInsert.setAge(AgeEnum.THREE);
        userInsert.setPrice(BigDecimal.TEN);
        userInsert.setDesc("asdf");
        userInsert.setTestType(1);
        userInsert.setVersion(99);
        userService.save(userInsert);

        QueryWrapper<H2User> ew = new QueryWrapper<>();
        ew.ge("age", AgeEnum.TWO.getValue());
        Long id99 = null;
        Map<Long, BigDecimal> idPriceMap = new HashMap<>();
        for (H2User u : userService.list(ew)) {
            idPriceMap.put(u.getTestId(), u.getPrice());
            if (u.getVersion() != null && u.getVersion() == 99) {
                id99 = u.getTestId();
            }
        }
        userService.update(new H2User().setPrice(BigDecimal.TEN).setVersion(99), null);
        ew = new QueryWrapper<>();
        ew.ge("age", AgeEnum.TWO.getValue());
        for (H2User u : userService.list(ew)) {
            if (u.getTestId().equals(id99)) {
                assertThat(u.getVersion().intValue()).as("optLocker should update version+=1").isEqualTo(100);
            } else {
                assertThat(u.getPrice()).as("other records should not be updated")
                        .isEqualTo(idPriceMap.get(u.getTestId()));
            }
        }
        userService.update(new H2User().setPrice(BigDecimal.ZERO), null);
        for (H2User u : userService.list(new QueryWrapper<>())) {
            assertThat(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP).intValue()).as("all records should be updated")
                    .isEqualTo(u.getPrice().setScale(2, RoundingMode.HALF_UP).intValue());
        }
        try {
            initBatchLimitation(3);
            userService.update(new H2User().setPrice(BigDecimal.ZERO), null);
            fail("SHOULD NOT REACH HERE");
        } catch (Exception e) {
            assertThat(checkIsDataUpdateLimitationException(e)).isTrue();
        }
    }
}

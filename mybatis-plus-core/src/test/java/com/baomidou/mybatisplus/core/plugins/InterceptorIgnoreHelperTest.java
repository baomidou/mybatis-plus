package com.baomidou.mybatisplus.core.plugins;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author miemie
 * @since 2020-08-02
 */
@Tag("unit")
class InterceptorIgnoreHelperTest {

    @BeforeEach
    void beforeEach() {
        init(Xx.class);
        init(Pp.class);
        init(Gg.class);
        init(ExtPp1.class);
        init(ExtPp2.class);
        init(ExtPp3.class);
    }

    @Test
    void m1() {
        checkTenantLine(Xx.class, "gg", true);
        checkTenantLine(Xx.class, "hh", false);
        checkTenantLine(Xx.class, "mm", true);

        checkTenantLine(Pp.class, "pp", false);
        checkTenantLine(Pp.class, "dd", true);
        checkTenantLine(Pp.class, "mj", false);

        checkTenantLine(Gg.class, "uu", true);

        checkOthers(Xx.class, "gg", "loli", false);
        checkOthers(Xx.class, "gg", "mn", false);
        checkOthers(Xx.class, "hh", "loli", true);
        checkOthers(Xx.class, "hh", "mn", true);

        checkOthers(Pp.class, "pp", "loli", true);
        checkOthers(Pp.class, "dd", "loli", false);

        // 不存在的
        checkOthers(Pp.class, "mj", "xxxxx", false);

        checkTenantLine(ExtPp1.class, "pp", false);
        checkTenantLine(ExtPp1.class, "dd", true);
        checkTenantLine(ExtPp1.class, "mj", false);

        checkTenantLine(ExtPp2.class, "pp", false);
        checkTenantLine(ExtPp2.class, "dd", true);

        // 缺省取当前类的
        checkTenantLine(ExtPp2.class, "mj", false);

        checkTenantLine(ExtPp3.class, "mj", true);

    }

    @Test
    void shouldFindInheritedDefaultMethodStrategyWhenOnlyChildIsRegistered() throws NoSuchMethodException {
        init(InheritingMapper.class);
        Method method = InheritingMapper.class.getMethod("skipTenantLine");

        IgnoreStrategy strategy = InterceptorIgnoreHelper.findIgnoreStrategy(InheritingMapper.class, method);
        assertThat(strategy).isNotNull();
        assertThat(strategy.getTenantLine()).isTrue();
    }

    @Test
    void shouldPreferMergedChildStrategyWhenParentIsRegistered() throws NoSuchMethodException {
        Method method = ExtPp2.class.getMethod("skipDynamicTableName");

        IgnoreStrategy strategy = InterceptorIgnoreHelper.findIgnoreStrategy(ExtPp2.class, method);
        assertThat(strategy.getDynamicTableName()).isTrue();
        assertThat(strategy.getTenantLine()).isTrue();
    }

    @Test
    void shouldUseChildClassStrategyForUnannotatedOverride() throws NoSuchMethodException {
        Method method = ExtPp3.class.getMethod("mj");

        IgnoreStrategy strategy = InterceptorIgnoreHelper.findIgnoreStrategy(ExtPp3.class, method);
        assertThat(strategy.getTenantLine()).isTrue();
    }

    @Test
    void shouldPreserveMapperOnlyCustomStrategiesWhenMethodOverridesAnotherKey() {
        init(CustomStrategyMapper.class);
        String id = CustomStrategyMapper.class.getName() + ".override";
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(id, "audit")).isTrue();
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(id, "archive")).isFalse();
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(id, "trace")).isTrue();
        assertThat(InterceptorIgnoreHelper.getIgnoreStrategy(id).getOthers())
                .containsOnlyKeys("audit", "archive", "trace");
    }

    @Test
    void shouldInheritUnspecifiedCustomStrategyValues() {
        init(CustomStrategyMapper.class);
        String id = CustomStrategyMapper.class.getName() + ".inherit";
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(id, "audit")).isTrue();
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(id, "archive")).isTrue();
    }

    @Test
    void shouldKeepMapperAndSiblingMethodStrategiesUnchanged() {
        init(CustomStrategyMapper.class);
        String namespace = CustomStrategyMapper.class.getName();
        assertThat(InterceptorIgnoreHelper.getIgnoreStrategy(namespace).getOthers()).containsEntry("audit", true)
                .containsEntry("archive", true).doesNotContainKey("trace");
        assertThat(InterceptorIgnoreHelper.willIgnoreOthersByKey(namespace + ".plain", "archive")).isTrue();
    }

    @InterceptorIgnore(others = {"audit@true", "archive@true"})
    interface CustomStrategyMapper {

        @InterceptorIgnore(others = {"archive@false", "trace@true"})
        void override();

        @InterceptorIgnore(others = "archive@")
        void inherit();

        void plain();
    }

    private void init(Class<?> clazz) {
        IgnoreStrategy ignoreStrategy = InterceptorIgnoreHelper.initSqlParserInfoCache(clazz);
        for (Method method : clazz.getMethods()) {
            InterceptorIgnoreHelper.initSqlParserInfoCache(ignoreStrategy, clazz.getName(), method);
        }
    }

    private void checkTenantLine(Class<?> clazz, String method, boolean mustTrue) {
        boolean result = InterceptorIgnoreHelper.willIgnoreTenantLine(clazz.getName().concat(".").concat(method));
        if (mustTrue) {
            assertThat(result).isTrue();
        } else {
            assertThat(result).isFalse();
        }
    }

    private void checkOthers(Class<?> clazz, String method, String key, boolean mustTrue) {
        boolean result = InterceptorIgnoreHelper.willIgnoreOthersByKey(clazz.getName().concat(".").concat(method), key);
        if (mustTrue) {
            assertThat(result).isTrue();
        } else {
            assertThat(result).isFalse();
        }
    }

    @InterceptorIgnore(tenantLine = "on", others = {"loli@1", "mn@1"})
    interface Xx {

        @InterceptorIgnore(others = {"loli@0", "mn@0"})
        void gg();

        @InterceptorIgnore(tenantLine = "off")
        void hh();

        @InterceptorIgnore(illegalSql = "off")
        void mm();

        void ds();
    }

    interface TenantIgnoringMapper {

        @InterceptorIgnore(tenantLine = "true")
        default void skipTenantLine() {
        }
    }

    interface InheritingMapper extends TenantIgnoringMapper {
    }

    interface Pp {

        @InterceptorIgnore(tenantLine = "0", others = "loli@1")
        void pp();

        @InterceptorIgnore(tenantLine = "1")
        void dd();

        @InterceptorIgnore
        void mj();

        @InterceptorIgnore(dynamicTableName = "true")
        default void skipDynamicTableName() {
        }
    }

    @InterceptorIgnore(tenantLine = "1")
    interface Gg {

        void uu();
    }

    interface ExtPp1 extends Pp {

    }

    @InterceptorIgnore(tenantLine = "1")
    interface ExtPp2 extends Pp {

        @InterceptorIgnore(tenantLine = "false")
        void mj();
    }

    @InterceptorIgnore(tenantLine = "true")
    interface ExtPp3 extends ExtPp2 {

        void mj();
    }
}

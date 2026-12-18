package com.baomidou.mybatisplus.spring.spi;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.override.MybatisMapperProxyFactory;
import com.baomidou.mybatisplus.core.toolkit.MybatisUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.target.AbstractLazyCreationTargetSource;

import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class SpringCompatibleSetTest {

    private final SpringCompatibleSet compatibleSet = new SpringCompatibleSet();
    private final BaseMapper<?> mapper = new MybatisMapperProxyFactory<>(BaseMapper.class).newInstance(null);

    @Test
    void unwrapsSingletonProxy() {
        assertThat(compatibleSet.getProxyTargetObject(new ProxyFactory(mapper).getProxy())).isSameAs(mapper);
    }

    @Test
    void unwrapsLazyProxyWithOrWithoutOuterProxy() {
        Object lazy = lazyProxy(() -> mapper);
        Object outer = new ProxyFactory(lazy).getProxy();

        assertThat(compatibleSet.getProxyTargetObject(lazy)).isSameAs(mapper);
        assertThat(compatibleSet.getProxyTargetObject(outer)).isSameAs(mapper);
        assertThat(MybatisUtils.getMapperProxy(outer).getMapperInterface()).isEqualTo(BaseMapper.class);
    }

    @Test
    void keepsInnerProxyWhenTargetIsNull() {
        Object inner = lazyProxy(() -> null);
        Object outer = new ProxyFactory(inner).getProxy();
        assertThat(compatibleSet.getProxyTargetObject(outer)).isNotNull().isSameAs(inner);
    }

    @Test
    void keepsInnerProxyWhenTargetLookupFails() {
        Object inner = lazyProxy(() -> {
            throw new Exception("Target unavailable");
        });
        Object outer = new ProxyFactory(inner).getProxy();
        assertThat(compatibleSet.getProxyTargetObject(outer)).isNotNull().isSameAs(inner);
    }

    private static Object lazyProxy(Callable<?> target) {
        return ProxyFactory.getProxy(BaseMapper.class, new AbstractLazyCreationTargetSource() {

            @Override
            protected Object createObject() throws Exception {
                return target.call();
            }
        });
    }
}

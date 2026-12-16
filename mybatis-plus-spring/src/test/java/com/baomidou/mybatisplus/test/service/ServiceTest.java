package com.baomidou.mybatisplus.test.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.override.MybatisMapperProxyFactory;
import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong 2021/1/19.
 */
@Tag("unit")
public class ServiceTest {

    static class Demo {

    }

    interface DemoMapper extends BaseMapper<Demo> {

    }

    static class DemoRepositoryImpl extends CrudRepository<DemoMapper, Demo> {

        public DemoRepositoryImpl(BaseMapper<Demo> baseMapper) {
            super.baseMapper = (DemoMapper) baseMapper;
        }
    }

    static class DemoRepositoryExtend extends DemoRepositoryImpl {

        public DemoRepositoryExtend(BaseMapper<Demo> baseMapper) {
            super(baseMapper);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void genericTest() {
        MybatisMapperProxyFactory<? extends BaseMapper<?>> mybatisMapperProxyFactory = new MybatisMapperProxyFactory<>(
                DemoMapper.class);
        BaseMapper<Demo> baseMapper = (BaseMapper<Demo>) mybatisMapperProxyFactory
                .newInstance(Mockito.mock(SqlSession.class));
        IRepository<Demo>[] services = new IRepository[]{new DemoRepositoryImpl(baseMapper),
                new DemoRepositoryExtend(baseMapper)};
        for (IRepository<Demo> service : services) {
            CrudRepository<?, ?> impl = (CrudRepository<?, ?>) service;
            assertThat(impl.getEntityClass()).isEqualTo(Demo.class);
            assertThat(impl.getMapperClass()).isEqualTo(DemoMapper.class);
        }
    }

    static class MyRepositoryImpl<M extends BaseMapper<T>, T> extends CrudRepository<M, T> {

    }

    static class MyRepositoryExtend extends MyRepositoryImpl<DemoMapper, Demo> {

    }

    @Test
    void shouldResolveSuperClassGenericType() {
        // 多重继承测试
        assertThat(ReflectionKit.getSuperClassGenericType(MyRepositoryExtend.class, CrudRepository.class, 0))
                .isEqualTo(DemoMapper.class);
        assertThat(ReflectionKit.getSuperClassGenericType(MyRepositoryExtend.class, CrudRepository.class, 1))
                .isEqualTo(Demo.class);
    }
}

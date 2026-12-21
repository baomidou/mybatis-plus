package com.baomidou.mybatisplus.test.h2.spring;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataChangeRecorderInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.h2.AgeEnum;
import com.baomidou.mybatisplus.test.h2.H2StudentMapper;
import com.baomidou.mybatisplus.test.h2.H2User;
import com.baomidou.mybatisplus.test.h2.H2UserMapper;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.defaults.DefaultSqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.*;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 Spring 测试公共支撑。
 */
public abstract class AbstractH2UserSpringSupport extends SpringDbTestSupport {

    @Autowired
    protected H2UserRepository userService;
    @Autowired
    protected SqlSessionFactory sqlSessionFactory;

    @Autowired
    protected H2StudentMapper h2StudentMapper;

    @Autowired
    protected H2UserMapper h2UserMapper;

    protected String testUuid;

    protected abstract String tablePrefix();

    protected String tableName() {
        return tablePrefix() + H2User.TABLE_NAME;
    }

    /**
     * 每个用例开始前由 tableDataSql 恢复种子数据。
     */
    @BeforeEach
    protected void setUp() {
        testUuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    @AfterEach
    protected void tearDown() {
        // 批量更新上限是拦截器上的粘性开关（只有 open 没有 close），用例把它调小过就要复位，
        // 不然后面用例里的全表更新会被判定超限。
        DataChangeRecorderInnerInterceptor recorder = dataChangeRecorder();
        if (recorder != null) {
            recorder.setBatchUpdateLimit(Integer.MAX_VALUE);
        }
    }

    @Override
    protected List<String> tableSql() {
        return List.of(H2User.tableSql(tableName()));
    }

    @Override
    protected String tableDataSql() {
        return """
                DELETE FROM %1$s;
                INSERT INTO %1$s (test_id, name, test_date, age, price, test_type, version, deleted) VALUES
                    (101, 'Tomcat', '2017-01-01 01:01:01', 3, 9.99, 1, 1, 0),
                    (102, 'Jerry', '2017-03-01 01:01:01', 2, 19.99, 2, 2, 0),
                    (103, 'Bob', '2017-04-01 01:01:01', 1, 99.99, 3, 3, 0),
                    (104, 'Joe', '2017-02-01 01:01:01', 1, 1.99, 1, 4, 0),
                    (105, 'Tony', '2017-02-01 01:01:01', 3, 1.99, 1, 5, 0),
                    (1010, '1010', '2017-02-01 01:01:01', 3, 1.99, 1, 5, 0),
                    (1011, '1011', '2017-02-01 01:01:01', 3, 1.99, 1, 5, 0),
                    (1012, '1012', '2017-02-01 01:01:01', 3, 1.99, 1, 5, 0);
                """.formatted(tableName());
    }

    protected DataChangeRecorderInnerInterceptor dataChangeRecorder() {
        if (sqlSessionFactory instanceof DefaultSqlSessionFactory) {
            Configuration configuration = sqlSessionFactory.getConfiguration();
            for (Interceptor interceptor : configuration.getInterceptors()) {
                if (interceptor instanceof MybatisPlusInterceptor) {
                    for (InnerInterceptor inner : ((MybatisPlusInterceptor) interceptor).getInterceptors()) {
                        if (inner instanceof DataChangeRecorderInnerInterceptor) {
                            return (DataChangeRecorderInnerInterceptor) inner;
                        }
                    }
                }
            }
        }
        return null;
    }

    public void initBatchLimitation(int limitation) {
        DataChangeRecorderInnerInterceptor recorder = dataChangeRecorder();
        if (recorder != null) {
            recorder.setBatchUpdateLimit(limitation).openBatchUpdateLimitation();
        }
    }

    protected boolean checkIsDataUpdateLimitationException(Throwable e) {
        if (e instanceof DataChangeRecorderInnerInterceptor.DataUpdateLimitationException) {
            return true;
        }
        if (e.getCause() == null) {
            return false;
        }
        return checkIsDataUpdateLimitationException(e.getCause());
    }

    protected H2User insertUser(String name) {
        H2User user = new H2User(name, AgeEnum.ONE);
        assertThat(userService.save(user)).as("插入 %s", name).isTrue();
        assertThat(user.getTestId()).as("主键由雪花生成后回填到实体").isNotNull();
        return user;
    }

    /* 绕过逻辑删除过滤读原始列，才看得到 deleted 和 last_updated_dt 的真实落库值 */
    protected Object columnOf(Long id, String column) {
        return jdbcTemplate
                .queryForObject("select " + column + " from " + tableName() + " where test_id = ?", Object.class, id);
    }

    /**
     * 模拟一群人
     *
     * @param size 这群人的数量
     * @param cardinal 这群人 id 的起始值
     * @return 返回模拟的一群人
     */
    protected List<H2User> mockUser(int size, long cardinal) {
        return new AbstractList<>() {

            @Override
            public H2User get(int index) {
                long id = cardinal + index + 1;
                H2User h2User = new H2User(id, Long.toHexString(id));
                h2User.setVersion(0);
                h2User.setPrice(BigDecimal.ZERO);
                return h2User;
            }

            @Override
            public int size() {
                return size;
            }
        };
    }
}

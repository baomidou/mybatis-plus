package com.baomidou.mybatisplus.test.issues.repositoryscan.spring;

import com.baomidou.mybatisplus.extension.repository.IRepository;
import org.apache.ibatis.jdbc.SqlRunner;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {AppConfigWithMapperScan.class})
@Tag("integration")
public class RepositoryMapperScanTest {

    @Autowired
    private DemoRepository demoService;

    @Autowired
    private DataSource dataSource;

    @Test
    void shouldScanRepositoryWithMapperScan() throws SQLException {
        new SqlRunner(dataSource.getConnection()).run("""
                 CREATE TABLE IF NOT EXISTS demo (
                      id BIGINT NOT NULL AUTO_INCREMENT,
                      name VARCHAR(30) NULL DEFAULT NULL ,
                      PRIMARY KEY (id)
                 );
                """);
        long before = demoService.count();
        Demo demo = new Demo();
        assertThat(demoService.save(demo)).isTrue();
        // 主键由 MP 生成,不依赖数据库自增
        assertThat(demo.getId()).isNotNull();
        assertThat(demoService.getById(demo.getId())).isNotNull();
        assertThat(demoService.saveBatch(List.of(new Demo(), new Demo()), IRepository.DEFAULT_BATCH_SIZE)).isTrue();
        assertThat(demoService.count()).isEqualTo(before + 3);
        // @MapperScan 按 @Repository 过滤,扫到的就是这张接口的 mapper
        assertThat(demoService.getBaseMapper()).isInstanceOf(DemoRepositoryMapper.class);
    }

}

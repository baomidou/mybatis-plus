package com.baomidou.mybatisplus.test.fill.batch;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.test.SpringDbTestSupport;
import com.baomidou.mybatisplus.test.fill.batch.model.PerformanceModel;
import com.baomidou.mybatisplus.test.fill.batch.service.IPerformanceModelService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(FillPerformanceConfig.class)
@Tag("integration")
class ServiceBatchFillTest extends SpringDbTestSupport {

    @Override
    protected List<String> tableSql() {
        return List.of("""
                CREATE TABLE IF NOT EXISTS t_fill_performance (
                    id BIGINT NOT NULL PRIMARY KEY,
                    a VARCHAR(30), b VARCHAR(30), c VARCHAR(30), d VARCHAR(30),
                    e VARCHAR(30), f VARCHAR(30), g VARCHAR(30), h VARCHAR(30),
                    i VARCHAR(30), j VARCHAR(30), k VARCHAR(30), l VARCHAR(30),
                    m VARCHAR(30), n VARCHAR(30)
                )
                """);
    }

    private static final int BATCH_SIZE = 5000;

    @Autowired
    private IPerformanceModelService performanceModelService;

    /**
     * 批量插入 5000 行只是冒烟,不断言耗时;真正钉住的是每一行都走完了自动填充,且没填到不该填的列。
     */
    @Test
    void shouldBatchFillWithoutTouchingUntargetedColumns() {
        // 表只有本用例在用,先清一次,后面才能用绝对条数断言
        performanceModelService.remove(new QueryWrapper<>());
        assertThat(performanceModelService.count()).isZero();

        List<PerformanceModel> list = new ArrayList<>();
        for (int i = 0; i < BATCH_SIZE; i++) {
            list.add(new PerformanceModel());
        }
        assertThat(performanceModelService.saveBatch(list)).isTrue();

        assertThat(performanceModelService.count()).isEqualTo((long) BATCH_SIZE);
        assertThat(performanceModelService.count(new QueryWrapper<PerformanceModel>().isNotNull("id")))
                .as("id 列没有自增,主键得靠 MP 生成").isEqualTo((long) BATCH_SIZE);
        // insertFill 用 setFieldValByName 填 c..m 这十列
        assertThat(performanceModelService.count(new QueryWrapper<PerformanceModel>().eq("c", "1234567890")))
                .isEqualTo((long) BATCH_SIZE);
        assertThat(performanceModelService.count(new QueryWrapper<PerformanceModel>().eq("m", "1234567890")))
                .isEqualTo((long) BATCH_SIZE);
        // a/b/k/n 不参与填充,不该被顺手写上值
        assertThat(performanceModelService.count(new QueryWrapper<PerformanceModel>().isNull("k")))
                .isEqualTo((long) BATCH_SIZE);
        assertThat(performanceModelService.count(new QueryWrapper<PerformanceModel>().isNull("a")))
                .isEqualTo((long) BATCH_SIZE);
    }
}

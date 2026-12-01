package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.generator.config.builder.GeneratorBuilder;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class ClickHouseTypeConvertTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Int32 | INTEGER", "UInt32 | LONG", "Nullable(UInt32) | LONG",
            "UInt64 | BIG_INTEGER", "Array(UInt32) | OBJECT", "Map(String, Int64) | MAP",
            "Array(Map(String, Int64)) | OBJECT", "LowCardinality(Nullable(String)) | STRING",
            "Tuple(Int32, String) | STRING", "Enum8('int32' = 1) | STRING",
            "SimpleAggregateFunction(sum, UInt64) | BIG_INTEGER", "Date | LOCAL_DATE", "Date32 | LOCAL_DATE",
            "DateTime64(3) | LOCAL_DATE_TIME"})
    void convertsDeclaredTypeBeforeItsArguments(String declaration, DbColumnType expected) {
        assertThat(ClickHouseTypeConvert.INSTANCE.processTypeConvert(GeneratorBuilder.globalConfig(), declaration))
                .isEqualTo(expected);
    }
}

package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class OracleTypeConvertTest {

    @ParameterizedTest
    @CsvSource({"BINARY_DOUBLE,DOUBLE", "BINARY_FLOAT,FLOAT", "RAW(16),BYTE_ARRAY", "LONG RAW,BYTE_ARRAY"})
    void distinguishesFloatingPointColumnsFromBinaryData(String declaration, DbColumnType expected) {
        assertThat(OracleTypeConvert.INSTANCE.processTypeConvert(new GlobalConfig.Builder().build(), declaration))
                .isEqualTo(expected);
    }
}

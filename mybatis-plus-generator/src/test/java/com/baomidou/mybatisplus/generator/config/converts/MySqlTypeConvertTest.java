package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class MySqlTypeConvertTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"geometry | BYTE_ARRAY", "POINT | BYTE_ARRAY", "linestring | BYTE_ARRAY",
            "polygon | BYTE_ARRAY", "multipoint | BYTE_ARRAY", "multilinestring | BYTE_ARRAY",
            "multipolygon | BYTE_ARRAY", "geomcollection | BYTE_ARRAY", "geometrycollection | BYTE_ARRAY",
            "enum('point','line') | STRING", "set('point','polygon') | STRING"})
    void mapsSpatialColumnsToConnectorBinaryValues(String declaration, DbColumnType expected) {
        assertThat(MySqlTypeConvert.INSTANCE.processTypeConvert(new GlobalConfig.Builder().build(), declaration))
                .isEqualTo(expected);
    }
}

package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.rules.DateType;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author nieqiurong
 */
@Tag("unit")
public class TypeConvertsTest {

    @Test
    void preservesPostgresTimeOfDay() {
        var converter = PostgreSqlTypeConvert.INSTANCE;
        var javaTime = new GlobalConfig.Builder().dateType(DateType.TIME_PACK).build();
        var jdbc = new GlobalConfig.Builder().dateType(DateType.SQL_PACK).build();
        for (String type : new String[]{"time", "time without time zone", "time(3) without time zone"}) {
            assertThat(converter.processTypeConvert(javaTime, type)).isEqualTo(DbColumnType.LOCAL_TIME);
            assertThat(converter.processTypeConvert(jdbc, type)).isEqualTo(DbColumnType.TIME);
        }
        assertThat(converter.processTypeConvert(javaTime, "timestamp(3) without time zone"))
                .isEqualTo(DbColumnType.LOCAL_DATE_TIME);
    }

    @Test
    void shouldGetTypeConvertForGaussDbTypes() {
        assertThat(TypeConverts.getTypeConvert(DbType.GAUSS)).isInstanceOf(DmTypeConvert.class);
        assertThat(TypeConverts.getTypeConvert(DbType.GAUSS_DB)).isInstanceOf(GaussDBSqlTypeConvert.class);
    }

    @Test
    void retainsTheJdbcIntervalValueInGeneratedProperties() {
        var config = new GlobalConfig.Builder().build();
        var convert = PostgreSqlTypeConvert.INSTANCE;
        for (String declaration : new String[]{"interval", "interval day to second(3)", "interval year to month"}) {
            assertThat(convert.processTypeConvert(config, declaration)).isEqualTo(DbColumnType.OBJECT);
        }
        assertThat(convert.processTypeConvert(config, "integer")).isEqualTo(DbColumnType.INTEGER);
    }
}

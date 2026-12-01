/*
 * Copyright (c) 2011-2025, baomidou (jobob@qq.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.baomidou.mybatisplus.generator.config.converts;

import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.ITypeConvert;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import com.baomidou.mybatisplus.generator.config.rules.IColumnType;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

import static com.baomidou.mybatisplus.generator.config.converts.TypeConverts.contains;
import static com.baomidou.mybatisplus.generator.config.converts.TypeConverts.containsAny;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.BIG_DECIMAL;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.BIG_INTEGER;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.DOUBLE;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.FLOAT;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.INTEGER;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.LONG;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.MAP;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.OBJECT;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.STRING;

/**
 * ClickHouse 字段类型转换
 *
 * @author urzeye
 * @since 2021年9月12日
 */
public class ClickHouseTypeConvert implements ITypeConvert {

    public static final ClickHouseTypeConvert INSTANCE = new ClickHouseTypeConvert();

    static final String[] INTEGER_TYPE = new String[]{"intervalyear", "intervalquarter", "intervalmonth",
            "intervalweek", "intervalday", "intervalhour", "intervalminute", "intervalsecond", "uint16", "uint8",
            "int16", "int8", "int32"};

    static final String[] BIGINTEGER_TYPE = new String[]{"uint256", "uint128", "uint64", "int256", "int128"};

    static final String[] BIGDECIMAL_TYPE = new String[]{"decimal32", "decimal64", "decimal128", "decimal256",
            "decimal"};

    static final String[] LONG_TYPE = new String[]{"int64", "uint32"};

    static final String[] STRING_TYPE = new String[]{"uuid", "char", "varchar", "text", "tinytext", "longtext", "blob",
            "tinyblob", "mediumblob", "longblob", "enum8", "enum16", "ipv4", "ipv6", "string", "fixedstring", "nothing",
            "nested", "tuple", "aggregatefunction", "unknown"};

    @Override
    public IColumnType processTypeConvert(@NotNull GlobalConfig globalConfig, @NotNull String fieldType) {
        return TypeConverts.use(baseType(fieldType)).test(containsAny(BIGINTEGER_TYPE).then(BIG_INTEGER))
                .test(containsAny(LONG_TYPE).then(LONG)).test(containsAny(INTEGER_TYPE).then(INTEGER))
                .test(containsAny(BIGDECIMAL_TYPE).then(BIG_DECIMAL)).test(contains("float32").then(FLOAT))
                .test(contains("float64").then(DOUBLE)).test(contains("map").then(MAP))
                .test(contains("array").then(OBJECT))
                .test(containsAny("date", "datetime", "datetime64").then(t -> toDateType(globalConfig, t)))
                .test(containsAny(STRING_TYPE).then(STRING)).or(STRING);
    }

    private String baseType(String declaration) {
        String type = declaration.trim();
        int open = type.indexOf('(');
        if (open < 0 || !type.endsWith(")")) {
            return type;
        }

        String name = type.substring(0, open).trim();
        switch (name.toLowerCase(Locale.ROOT)) {
            case "nullable" :
            case "lowcardinality" :
                return baseType(type.substring(open + 1, type.length() - 1));
            case "simpleaggregatefunction" :
                int comma = type.indexOf(',', open + 1);
                return comma < 0 ? name : baseType(type.substring(comma + 1, type.length() - 1));
            default :
                return name;
        }
    }

    /**
     * 转换为日期类型
     *
     * @param config 配置信息
     * @param type 类型
     * @return 返回对应的列类型
     */
    public static IColumnType toDateType(GlobalConfig config, String type) {
        switch (config.getDateType()) {
            case SQL_PACK :
                if ("date".equalsIgnoreCase(type) || "date32".equalsIgnoreCase(type)) {
                    return DbColumnType.DATE_SQL;
                }
                return DbColumnType.TIMESTAMP;
            case TIME_PACK :
                if ("date".equalsIgnoreCase(type) || "date32".equalsIgnoreCase(type)) {
                    return DbColumnType.LOCAL_DATE;
                }
                return DbColumnType.LOCAL_DATE_TIME;
            default :
                return DbColumnType.DATE;
        }
    }

}

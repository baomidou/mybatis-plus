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

import java.util.regex.Pattern;

import static com.baomidou.mybatisplus.generator.config.converts.TypeConverts.contains;
import static com.baomidou.mybatisplus.generator.config.converts.TypeConverts.containsAny;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.BIG_DECIMAL;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.BOOLEAN;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.BYTE_ARRAY;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.DOUBLE;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.FLOAT;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.INTEGER;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.LONG;
import static com.baomidou.mybatisplus.generator.config.rules.DbColumnType.STRING;

/**
 * PostgreSQL 字段类型转换
 *
 * @author hubin, hanchunlin
 * @since 2017-01-20
 */
public class PostgreSqlTypeConvert implements ITypeConvert {

    private static final Pattern INTERVAL_TYPE = Pattern.compile("interval(?:[ (].*)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern LOCAL_TIME_TYPE = Pattern.compile("time(?:\\(\\d+\\))?(?: without time zone)?");

    public static final PostgreSqlTypeConvert INSTANCE = new PostgreSqlTypeConvert();

    /**
     * {@inheritDoc}
     */
    @Override
    public IColumnType processTypeConvert(@NotNull GlobalConfig config, @NotNull String fieldType) {
        if (INTERVAL_TYPE.matcher(fieldType).matches()) {
            // 保留 pgJDBC 的 PGInterval，使读回的值可以直接绑定回 interval 列。
            return DbColumnType.OBJECT;
        }
        return TypeConverts.use(fieldType).test(containsAny("char", "text", "json", "enum").then(STRING))
                .test(contains("bigint").then(LONG)).test(contains("int").then(INTEGER))
                .test(containsAny("date", "time").then(t -> toDateType(config, t))).test(contains("bit").then(BOOLEAN))
                .test(containsAny("decimal", "numeric").then(BIG_DECIMAL)).test(contains("bytea").then(BYTE_ARRAY))
                .test(contains("float").then(FLOAT)).test(contains("double").then(DOUBLE))
                .test(contains("boolean").then(BOOLEAN)).or(STRING);
    }

    /**
     * 转换为日期类型
     *
     * @param config 配置信息
     * @param type 类型
     * @return 返回对应的列类型
     */
    public static IColumnType toDateType(GlobalConfig config, String type) {
        // format_type 会把普通 TIME 展开为 time[(precision)] without time zone。
        String dateType = LOCAL_TIME_TYPE.matcher(type).matches() ? "time" : type;
        switch (config.getDateType()) {
            case SQL_PACK :
                switch (dateType) {
                    case "date" :
                        return DbColumnType.DATE_SQL;
                    case "time" :
                        return DbColumnType.TIME;
                    default :
                        return DbColumnType.TIMESTAMP;
                }
            case TIME_PACK :
                switch (dateType) {
                    case "date" :
                        return DbColumnType.LOCAL_DATE;
                    case "time" :
                        return DbColumnType.LOCAL_TIME;
                    default :
                        return DbColumnType.LOCAL_DATE_TIME;
                }
            default :
                return DbColumnType.DATE;
        }
    }
}

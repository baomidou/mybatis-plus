package com.baomidou.mybatisplus.generator.config.querys;

import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.converts.OracleTypeConvert;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class OracleQueryTest {

    @Test
    void retainsNegativeScaleWhenBuildingNumberDeclarations() throws Exception {
        var query = new OracleQuery();
        var config = new GlobalConfig.Builder().build();
        try (var connection = DriverManager
                .getConnection("jdbc:h2:mem:oracle_number_scale;MODE=Oracle;NON_KEYWORDS=KEY,POSITION");
                var statement = connection.createStatement()) {
            statement.execute(
                    "CREATE TABLE all_tab_columns(owner varchar,table_name varchar,column_name varchar,"
                            + "data_type varchar,data_precision int,data_scale int,column_id int)");
            statement.execute(
                    "CREATE TABLE all_col_comments(owner varchar,table_name varchar,column_name varchar,comments varchar)");
            statement.execute(
                    "CREATE TABLE all_constraints(owner varchar,table_name varchar,constraint_name varchar,constraint_type varchar)");
            statement.execute(
                    "CREATE TABLE all_cons_columns(owner varchar,column_name varchar,constraint_name varchar,position int)");
            statement.execute(
                    "INSERT INTO all_tab_columns VALUES ('APP','AMOUNTS','ROUNDED','NUMBER',8,-3,1),"
                            + "('APP','AMOUNTS','PLAIN','NUMBER',8,0,2),('APP','AMOUNTS','FRACTION','NUMBER',8,2,3)");
            statement.execute(
                    "INSERT INTO all_col_comments SELECT owner,table_name,column_name,NULL FROM all_tab_columns");
            String sql = String.format(query.tableFieldsSql().replace("#schema", "APP"), "AMOUNTS", "AMOUNTS");
            try (var rows = statement.executeQuery(sql)) {
                assertThat(rows.next()).isTrue();
                String rounded = rows.getString(query.fieldType());
                assertThat(rounded).isEqualTo("NUMBER(8,-3)");
                assertThat(OracleTypeConvert.INSTANCE.processTypeConvert(config, rounded))
                        .isEqualTo(DbColumnType.BIG_DECIMAL);
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(query.fieldType())).isEqualTo("NUMBER(8)");
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(query.fieldType())).isEqualTo("NUMBER(8,2)");
            }
        }
    }
}

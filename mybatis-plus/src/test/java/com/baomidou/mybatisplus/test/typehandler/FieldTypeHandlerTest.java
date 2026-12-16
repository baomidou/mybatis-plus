package com.baomidou.mybatisplus.test.typehandler;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.test.DbTestSupport;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class FieldTypeHandlerTest extends DbTestSupport<FieldTypeHandlerTest.JsonNameMapper> {

    @Test
    void shouldApplyFieldTypeHandlerToLambdaConditionAndResult() {
        String json = "{\"name\":\"Tomcat\"}";
        doTestAutoCommit(mapper -> assertThat(mapper.insert(new JsonNameUser(101L, json))).isEqualTo(1));

        doTest(
                mapper -> assertThat(
                        mapper.selectList(
                                Wrappers.<JsonNameUser>lambdaQuery().enableAutoMapping()
                                        .eq(JsonNameUser::getName, json)))
                        .extracting(JsonNameUser::getName).containsExactly("Tomcat OK"));
    }

    @Test
    void shouldApplyFieldTypeHandlerToBatchUpdate() {
        doTestAutoCommit(
                mapper -> assertThat(mapper.insert(new JsonNameUser(101L, "{\"name\":\"Tomcat\"}"))).isEqualTo(1));

        doTest(
                mapper -> assertThat(
                        mapper.updateById(
                                List.of(
                                        new JsonNameUser(101L, "{\"name\":\"hi 101\"}"),
                                        new JsonNameUser(102L, "{\"name\":\"hi 102\"}"))))
                        .singleElement().satisfies(batch -> assertThat(batch.getUpdateCounts()).containsExactly(1, 0)));

        doTest(mapper -> assertThat(mapper.selectById(101L).getName()).isEqualTo("hi 101 OK"));
    }

    @Override
    protected List<String> tableSql() {
        return List.of(
                "DROP TABLE IF EXISTS zz_field_type_handler_user",
                "CREATE TABLE zz_field_type_handler_user (id BIGINT PRIMARY KEY, name VARCHAR(30))");
    }

    interface JsonNameMapper extends BaseMapper<JsonNameUser> {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @TableName(value = "zz_field_type_handler_user", autoResultMap = true)
    static class JsonNameUser {

        private Long id;

        @TableField(typeHandler = JsonNameTypeHandler.class)
        private String name;
    }

    public static class JsonNameTypeHandler extends BaseTypeHandler<String> {

        @Override
        public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
                throws SQLException {
            ps.setString(i, JSON.parseObject(parameter).getString("name"));
        }

        @Override
        public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
            return rs.getString(columnName) + " OK";
        }

        @Override
        public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
            return rs.getString(columnIndex);
        }

        @Override
        public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
            return cs.getString(columnIndex);
        }
    }
}
